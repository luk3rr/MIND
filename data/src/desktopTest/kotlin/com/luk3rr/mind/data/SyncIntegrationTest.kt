/*
 * Filename: SyncIntegrationTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions")

package com.luk3rr.mind.data

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceRenameInput
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.sync.DeviceOutcome
import com.luk3rr.mind.core.sync.Direction
import com.luk3rr.mind.core.sync.HistoryResult
import com.luk3rr.mind.core.sync.PLANNING_NAME
import com.luk3rr.mind.core.sync.SyncAction
import com.luk3rr.mind.core.sync.WorkspaceOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val FOLDER = DEVICE_FOLDER
private const val WAIT_MS = 10_000L
private const val PAD_ROWS = 50
private const val ROUNDS = 40
private const val NANOS_PER_MS = 1_000_000L
private const val BIG_LIMIT_MS = 20_000L
private const val QUICK_LIMIT_MS = 1_000L

/** A folder copied from another device gets an identity and a writer of its own. */
internal fun forgetWhoItWas(dir: File) {
    File(dir, "sync").deleteRecursively()
    File(dir, WRITER_ID_FILE).delete()
}

private fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data

private class Gathered : ByteSink {
    private val out = ByteArrayOutputStream()

    override suspend fun write(bytes: ByteArray, length: Int) = out.write(bytes, 0, length)

    fun bytes(): ByteArray = out.toByteArray()
}

private fun sourceOf(bytes: ByteArray) = object : ByteSource {
    private val input = ByteArrayInputStream(bytes)

    override suspend fun read(buffer: ByteArray): Int = input.read(buffer)

    override fun close() = Unit
}

private suspend fun Device.plan(subject: String) {
    core.planning.createSubject(subject).data()
}

private suspend fun Device.subjects() = core.planning.load().data().queue.map { it.title }.sorted()

private fun test(block: suspend () -> Unit) = runBlocking { block() }

/** Waits for [check] to hold; while the other device swaps the database a read may fail for a moment (Windows). */
private suspend fun eventually(what: String, check: suspend () -> Boolean) {
    val until = System.currentTimeMillis() + WAIT_MS
    while (!runCatching { check() }.getOrDefault(false)) {
        check(System.currentTimeMillis() < until) { "gave up waiting for: $what" }
        delay(50)
    }
}

class SyncIntegrationTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val folders = mutableListOf<File>()

    @AfterTest
    fun remove() {
        scope.cancel()
        folders.forEach { it.deleteRecursively() }
    }

    private fun fresh(): File = copyFixtureDataDir("practice", FOLDER).also {
        File(it, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
        folders += it
    }

    private fun scratch(prefix: String): File = scratchFolder(prefix).also { folders += it }

    /**
     * Two devices that start from the same data folder, paired over real TLS on this machine. [spare] gets a copy of
     * that folder too, for a third device. It is copied while no device is running: the files of an open database come
     * and go under a copy.
     */
    private suspend fun pairedDevices(spare: File? = null): Pair<Device, Device> {
        val aDir = fresh()
        val first = Device(aDir, "a", scope)
        first.engine.syncIdOf(1)
        first.stop()
        val bDir = scratch("mind-device-b-").also {
            aDir.copyRecursively(it, true)
        }
        forgetWhoItWas(bDir)
        spare?.let {
            aDir.copyRecursively(it, true)
            forgetWhoItWas(it)
        }
        val a = Device(aDir, "a", scope)
        val b = Device(bDir, "b", scope)
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        b.engine.pair(a.engine.offerPairing().qrText)
        return a to b
    }

    private suspend fun same(vararg devices: Device) = devices.map { it.topics().sorted() }.distinct().size == 1

    private fun copiesOf(device: Device) = File(device.dir, "workspaces/$FOLDER/sync-backups").list().orEmpty()

    private suspend fun Device.sync(from: Device): WorkspaceOutcome {
        val outcome = engine.syncNow(from.identity.deviceId).single()
        return checkNotNull(outcome.workspaces.singleOrNull()) { "$name from ${from.name}: $outcome" }
    }

    @Test
    fun aWorkspaceDeletedOnOneDeviceIsDeletedOnTheOtherWithABackupThatImportsBack() = test {
        val (a, b) = pairedDevices()
        b.sync(a)
        kotlinx.coroutines.delay(5)
        a.core.workspaces.delete(com.luk3rr.mind.core.contract.WorkspaceDeleteInput(1)).data()
        val outcome = b.engine.syncNow(a.identity.deviceId).single()
        assertEquals(null, outcome.problem, "$outcome")
        // The exchange b asked for first left a one to do on its side, which may bring the deletion before this one.
        eventually("b deleted the workspace") { (b.core as DefaultCoreApi).syncCatalog.list().isEmpty() }
        val kept = File(b.dir, "deleted-workspaces").listFiles().orEmpty().single()
        assertTrue(kept.name.endsWith(".zip"), kept.name)
        val restored = kept.inputStream().use { input ->
            b.core.backup.import(object : com.luk3rr.mind.core.backup.ByteSource {
                override suspend fun read(buffer: ByteArray) = input.read(buffer)

                override fun close() = Unit
            }).data()
        }
        assertTrue("Chemistry" in b.topicsOf(restored.id), "the backup has the data of the workspace")
        a.stop()
        b.stop()
    }

    @Test
    fun aRenamedAndArchivedWorkspaceIsSoOnTheOtherDeviceAndComesBack() = test {
        val (a, b) = pairedDevices()
        b.sync(a)
        delay(5)
        a.core.workspaces.rename(WorkspaceRenameInput(1, "Química 2027")).data()
        a.core.workspaces.archive(1).data()
        eventually("b has it archived under the new name") {
            b.engine.syncNow(a.identity.deviceId)
            val list = b.core.listWorkspaces().data()
            list.workspaces.isEmpty() && list.archived.single().name == "Química 2027"
        }
        b.core.workspaces.restore(1).data()
        eventually("a has it back") {
            b.sync(a)
            a.core.listWorkspaces().data().workspaces.single().name == "Química 2027"
        }
        a.stop()
        b.stop()
    }

    @Test
    fun theStatusSaysWhenDataIsMoving() = test {
        val (a, b) = pairedDevices()
        a.rename("Chemistry", "Chemistry from a")
        val seen = mutableListOf<Boolean>()
        val watching = CoroutineScope(Dispatchers.Unconfined).launch {
            b.engine.status.collect { seen += it.exchanging }
        }
        b.sync(a)
        eventually("the exchange ended") { !b.engine.status.value.exchanging }
        watching.cancel()
        assertTrue(true in seen, "$seen")
        a.stop()
        b.stop()
    }

    @Test
    fun twoDevicesConvergeInBothDirectionsOverRealTls() = test {
        val (a, b) = pairedDevices()
        a.rename("Chemistry", "Chemistry from a")
        assertEquals(SyncAction.PULLED, b.sync(a).action)
        assertTrue("Chemistry from a" in b.topics())
        eventually("a compared the whole content of b") { b.engine.status.value.devices.single().problem == null }

        b.rename("Geology", "Geology from b")
        b.sync(a)
        eventually("a receives the change of b") { "Geology from b" in a.topics() }
        assertTrue(same(a, b))
        eventually("nothing is left to exchange") { b.sync(a).action == SyncAction.NOTHING }
        a.stop()
        b.stop()
    }

    @Test
    fun changesMadeOnBothSidesAreMergedAndACopyIsKeptFirst() = test {
        val (a, b) = pairedDevices()
        a.rename("Chemistry", "Chemistry from a")
        b.rename("Geology", "Geology from b")
        assertEquals(SyncAction.PULLED, b.sync(a).action)
        eventually("a receives the change of b") { "Geology from b" in a.topics() }
        assertTrue("Chemistry from a" in b.topics() && "Geology from b" in b.topics())
        assertTrue(same(a, b))
        assertTrue(copiesOf(b).isNotEmpty())
        a.stop()
        b.stop()
    }

    @Test
    fun nothingIsAppliedWhenTheCopyCannotBeKept() = test {
        val (a, b) = pairedDevices()
        a.rename("Chemistry", "Chemistry from a")
        File(b.dir, "workspaces/$FOLDER/sync-backups").writeText("in the way")
        val before = b.topics()
        val outcome = b.engine.syncNow().single()
        assertTrue(outcome.problem != null || outcome.workspaces.single().action == SyncAction.FAILED)
        assertEquals(before, b.topics())
        a.stop()
        b.stop()
    }

    @Test
    fun theAppKeepsWritingWhileChangesArrive() = test {
        val (a, b) = pairedDevices()
        b.sync(a)
        a.rename("Chemistry", "Chemistry from a")
        coroutineScope {
            val writing = async(Dispatchers.Default) {
                var name = "Geology"
                repeat(ROUNDS) { round -> b.rename(name, "Geology $round").also { name = "Geology $round" } }
            }
            repeat(3) { assertTrue(b.sync(a).action != SyncAction.FAILED) }
            writing.await()
        }
        b.sync(a)
        eventually("both end the same") { same(a, b) }
        assertTrue("Chemistry from a" in a.topics() && "Geology ${ROUNDS - 1}" in a.topics())
        a.stop()
        b.stop()
    }

    @Test
    fun aDeviceWithoutTheWorkspaceReceivesItWholeAndThenOnlyChanges() = test {
        val (a, b) = pairedDevices()
        val dir = fresh()
        val c = Device(dir, "c", scope)
        c.engine.setEnabled(true)
        c.engine.pair(a.engine.offerPairing().qrText)
        val syncId = a.engine.syncIdOf(1)
        fun of(outcome: DeviceOutcome) = outcome.workspaces.single { it.syncId == syncId }.action
        assertEquals(SyncAction.PULLED, of(c.engine.syncNow(a.identity.deviceId).single()))
        val received = (c.core as DefaultCoreApi).syncCatalog.list().last()
        // The workspace c already had goes to a as well, without anyone choosing it.
        eventually("a receives the workspace of c") { (a.core as DefaultCoreApi).syncCatalog.list().size == 2 }
        a.rename("Chemistry", "Chemistry after the copy")
        assertEquals(SyncAction.PULLED, of(c.engine.syncNow(a.identity.deviceId).single()))
        assertTrue("Chemistry after the copy" in c.topicsOf(received.id))
        a.stop()
        b.stop()
        c.stop()
    }

    @Test
    fun theHistoryOfBothDevicesTellsWhatTravelledAndStaysOnEach() = test {
        val (a, b) = pairedDevices()
        b.sync(a)
        a.rename("Chemistry", "Chemistry from a")
        b.sync(a)
        val received = b.engine.history().entries.first { !it.wholeCopy }
        assertEquals(Direction.RECEIVED to HistoryResult.DONE, received.direction to received.result)
        assertTrue(received.items.kinds.single().names.any { it.name == "Chemistry from a" })
        eventually("a learns that b applied it") {
            a.engine.history().entries.any { it.direction == Direction.SENT && it.items == received.items }
        }
        assertTrue(File(b.dir, "sync/history.json").isFile)
        File(a.dir, "sync/history.json").writeText("not a history")
        assertFailsWith<Exception> { a.engine.history() }
        a.rename("Geology", "Geology from a")
        // The broken history does not stop the exchange. The pull that a asks of b in the background may bring the
        // change before this round (BL-46), so what counts is that it arrived, not which round brought it.
        assertTrue(b.sync(a).action in setOf(SyncAction.PULLED, SyncAction.NOTHING))
        assertTrue("Geology from a" in b.topics())
        eventually("the history starts again") { a.engine.history().entries.isNotEmpty() }
        a.stop()
        b.stop()
    }

    @Test
    fun thePlanningOfEachSideReachesTheOtherAndARestoredBackupStartsOver() = test {
        val (a, b) = pairedDevices()
        a.plan("Algebra")
        b.plan("Biology")
        b.engine.syncNow()
        eventually("both have both subjects") {
            a.subjects() == listOf("Algebra", "Biology") && b.subjects() == a.subjects()
        }
        val backup = Gathered().also { a.core.planning.exportBackup(it).data() }.bytes()
        a.plan("Chemistry")
        b.engine.syncNow()
        eventually("b has the third") { "Chemistry" in b.subjects() }

        a.core.planning.prepareImport(sourceOf(backup)).data()
        a.core.planning.confirmImport().data()
        assertEquals(listOf("Algebra", "Biology"), a.subjects())
        a.engine.syncNow()

        eventually("what the peer has comes back") { "Chemistry" in a.subjects() && a.subjects() == b.subjects() }
        assertTrue(b.engine.history().entries.any { it.what == PLANNING_NAME })
        a.stop()
        b.stop()
    }

    @Test
    fun aWorkspaceRestoredFromABackupIsALogOfItsOwn() = test {
        val (a, b) = pairedDevices()
        b.sync(a)
        val backup = Gathered().also { a.core.backup.export(1, it).data() }.bytes()
        val copy = a.core.backup.import(sourceOf(backup)).data()
        val catalog = (a.core as DefaultCoreApi).syncCatalog
        val restored = catalog.list().first { it.id == copy.id }
        val original = catalog.list().first { it.id == 1 }
        assertNotEquals(
            catalog.exchanging(original) { it.head().logId },
            catalog.exchanging(restored) { it.head().logId },
        )
        a.stop()
        b.stop()
    }

    @Test
    fun threeDevicesPassChangesAlong() = test {
        val dir = scratch("mind-device-c-")
        val (a, b) = pairedDevices(spare = dir)
        val c = Device(dir, "c", scope)
        c.engine.setEnabled(true)
        c.engine.pair(b.engine.offerPairing().qrText)
        a.engine.syncIdOf(1)
        a.rename("Chemistry", "Chemistry from a")
        c.rename("Geology", "Geology from c")
        // a and c never meet: b carries what each one wrote.
        b.sync(a)
        c.sync(b)
        eventually("b receives the change of c") { "Geology from c" in b.topics() }
        b.sync(a)
        eventually("all three end the same") { same(a, b, c) }
        assertTrue("Chemistry from a" in c.topics() && "Geology from c" in a.topics())
        a.stop()
        b.stop()
        c.stop()
    }

    @Test
    fun aWorkspaceOfFiftyMegabytesIsComparedInTimeAndAnUnchangedOneIsQuick() = test {
        val (a, b) = pairedDevices()
        (a.core as DefaultCoreApi).close()
        val driver = writableDriver(File(a.dir, "workspaces/$FOLDER/workspace.db").path)
        driver.execute(null, "CREATE TABLE pad (data BLOB)", 0)
        repeat(PAD_ROWS) { driver.execute(null, "INSERT INTO pad VALUES (randomblob(1048576))", 0) }
        driver.close()
        a.rename("Chemistry", "Chemistry big")
        val started = System.nanoTime()
        assertEquals(SyncAction.PULLED, b.sync(a).action)
        val big = (System.nanoTime() - started) / NANOS_PER_MS
        assertTrue(big < BIG_LIMIT_MS, "50 MB took $big ms")
        eventually("a has compared too") { b.sync(a).action == SyncAction.NOTHING }

        val again = System.nanoTime()
        assertEquals(SyncAction.NOTHING, b.sync(a).action)
        val quick = (System.nanoTime() - again) / NANOS_PER_MS
        assertTrue(quick < QUICK_LIMIT_MS, "an unchanged workspace took $quick ms")
        println("SYNC-TIMING big=$big ms unchanged=$quick ms")
        a.stop()
        b.stop()
    }

    @Test
    fun aTypedCodeAndTheAddressPairTwoDevicesOverRealTls() = test {
        val aDir = fresh()
        val a = Device(aDir, "a", scope)
        val b = Device(fresh(), "b", scope)
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        val invite = a.engine.offerPairing()
        val address = invite.address
        val wrong = assertFailsWith<com.luk3rr.mind.core.sync.SyncException> {
            b.engine.pair(
                "AAAA-BBBB-CCCC",
                com.luk3rr.mind.core.sync.PeerAddress("127.0.0.1", address.substringAfter(':').toInt()),
            )
        }
        assertEquals(com.luk3rr.mind.core.sync.SyncErrorCode.PAIR_REFUSED, wrong.code)
        b.engine.pair(
            invite.code,
            com.luk3rr.mind.core.sync.PeerAddress("127.0.0.1", address.substringAfter(':').toInt()),
        )
        assertEquals(a.identity.fingerprint, b.state.paired().single().fingerprint)
        assertEquals(b.identity.fingerprint, a.state.paired().single().fingerprint)
        a.stop()
        b.stop()
    }

    @Test
    fun anAddressTypedByHandIsCheckedAgainstThePairedCertificate() = test {
        val (a, b) = pairedDevices()
        val port = checkNotNull(a.engine.status.value.port)
        b.engine.setAddress(a.identity.deviceId, "127.0.0.1", port)
        assertEquals(port, b.state.paired().single().address?.port)
        // another device listening where the person typed: its certificate is not the paired one
        val stranger = Device(fresh(), "c", scope)
        stranger.engine.setEnabled(true)
        val strangerPort = checkNotNull(stranger.engine.status.value.port)
        assertFailsWith<com.luk3rr.mind.core.sync.PeerUnreachableException> {
            b.engine.setAddress(a.identity.deviceId, "127.0.0.1", strangerPort)
        }
        assertEquals(port, b.state.paired().single().address?.port)
        stranger.stop()
        a.stop()
        b.stop()
    }

    @Test
    fun theStateLivesOutsideTheExchangedDatabases() = test {
        val (a, b) = pairedDevices()
        b.engine.syncNow()
        assertTrue(File(a.dir, "sync/state.json").isFile)
        assertTrue(File(a.dir, "sync/identity.key").isFile)
        val manifest = a.snapshots.create(FOLDER, "Study")
        val text = File(
            a.dir,
            "workspaces/$FOLDER/sync-tmp/${manifest.snapshotId}.db",
        ).readBytes().decodeToString(throwOnInvalidSequence = false)
        assertTrue("mind-sync:" !in text && "BEGIN PRIVATE" !in text)
        a.stop()
        b.stop()
        scope.cancel()
    }
}
