/*
 * Filename: SyncIntegrationTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions")

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicRenameInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.sync.KeepVersion
import com.luk3rr.mind.core.sync.PairingWindow
import com.luk3rr.mind.core.sync.PeerConnector
import com.luk3rr.mind.core.sync.SyncAction
import com.luk3rr.mind.core.sync.SyncEngine
import com.luk3rr.mind.core.sync.VersionVector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val FOLDER = "study"
private const val WAIT_MS = 10_000L
private const val PAD_ROWS = 50
private const val NANOS_PER_MS = 1_000_000L
private const val BIG_LIMIT_MS = 20_000L
private const val QUICK_LIMIT_MS = 1_000L

private val KNOWN = KnownMigrations(
    app = GeneratedMigrations.app.map { it.id },
    workspace = GeneratedMigrations.workspace.map { it.id },
)

private fun test(block: suspend () -> Unit) = runBlocking { block() }

/** One device: its own data folder, its own identity, a real TLS server and the engine over them. */
private class Device(val dir: File, val name: String, private val scope: CoroutineScope) {
    val identity = DeviceIdentity.loadOrCreate(
        dir.path,
        name,
        IdSource {
            java.util.UUID.randomUUID().toString()
        },
    ) { NOW }
    val state = FileSyncState(dir.path)
    val core: CoreApi = DefaultCoreApi(BundledStoreFactory { identity.deviceId }, dir.path, KNOWN) { NOW }
    val snapshots = FileSnapshotStore(dir.path, KNOWN, { NOW })
    val server = TlsSyncServer(identity, { fingerprint ->
        runBlocking { state.paired().firstOrNull { it.fingerprint == fingerprint }?.deviceId }
    })
    val engine = SyncEngine(
        identity = identity,
        state = state,
        snapshots = snapshots,
        catalog = (core as DefaultCoreApi).syncCatalog,
        connector = PeerConnector { address, fingerprint -> TlsPeerClient(identity, address, fingerprint) },
        server = server,
        discovery = object : com.luk3rr.mind.core.sync.Discovery {
            override fun announce(port: Int, deviceId: String, name: String) = Unit

            override fun stopAnnounce() = Unit

            override fun find() = emptyFlow<com.luk3rr.mind.core.sync.DiscoveredPeer>()
        },
        window = PairingWindow({ NOW }, ::newPairingSecret),
        proofs = HmacPairingProofs,
        ids = IdSource { java.util.UUID.randomUUID().toString() },
        scope = scope,
        nowMs = { NOW },
        appVersion = "test",
        localHost = { "127.0.0.1" },
    )

    suspend fun topics(): List<String> {
        check(core.openWorkspace(1) is Result.Ok)
        return (core.topics.list(WorkspaceOnlyInput(1)) as Result.Ok).data.topics.map { it.name }
    }

    suspend fun rename(from: String, to: String) {
        check(core.openWorkspace(1) is Result.Ok)
        val topic = (core.topics.list(WorkspaceOnlyInput(1)) as Result.Ok).data.topics.first { it.name == from }
        check(core.topics.rename(TopicRenameInput(1, topic.id, to)) is Result.Ok)
    }

    fun vector(): VersionVector = runBlocking { snapshots.stateOf(FOLDER).vector }

    fun stop() {
        server.stop()
        (core as DefaultCoreApi).close()
    }
}

private suspend fun eventually(what: String, check: suspend () -> Boolean) {
    val until = System.currentTimeMillis() + WAIT_MS
    while (!check()) {
        check(System.currentTimeMillis() < until) { "gave up waiting for: $what" }
        delay(50)
    }
}

class SyncIntegrationTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Two devices that start from the same data folder, paired over real TLS on this machine. */
    private suspend fun pairedDevices(): Pair<Device, Device> {
        val aDir = copyFixtureDataDir("practice", FOLDER).also {
            File(it, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
        }
        val first = Device(aDir, "a", scope)
        val syncId = first.engine.syncIdOf(1)
        first.stop()
        val bDir = java.nio.file.Files.createTempDirectory("mind-device-b-").toFile().also {
            aDir.copyRecursively(it, true)
        }
        File(bDir, "sync").deleteRecursively()
        val a = Device(aDir, "a", scope)
        val b = Device(bDir, "b", scope)
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        b.engine.pair(a.engine.offerPairing().qrText)
        a.engine.link(b.identity.deviceId, syncId, true)
        b.engine.link(a.identity.deviceId, syncId, true)
        return a to b
    }

    @Test
    fun twoDevicesConvergeInBothDirectionsOverRealTls() = test {
        val (a, b) = pairedDevices()
        assertEquals(a.vector(), b.vector())

        a.rename("Chemistry", "Chemistry from a")
        val first = b.engine.syncNow().single().workspaces.single()
        assertEquals(SyncAction.PULLED, first.action)
        assertTrue("Chemistry from a" in b.topics())
        assertEquals(a.vector(), b.vector())

        b.rename("Geology", "Geology from b")
        assertEquals(SyncAction.ASKED_PEER, b.engine.syncNow().single().workspaces.single().action)
        eventually("a receives the change of b") { "Geology from b" in a.topics() }
        assertEquals(a.vector(), b.vector())

        assertEquals(SyncAction.NOTHING, b.engine.syncNow().single().workspaces.single().action)
        a.stop()
        b.stop()
    }

    @Test
    fun aConflictWaitsForTheChoiceAndThenBothEndTheSame() = test {
        val (a, b) = pairedDevices()
        a.rename("Chemistry", "Chemistry from a")
        b.rename("Geology", "Geology from b")
        val outcome = b.engine.syncNow().single().workspaces.single()
        assertEquals(SyncAction.CONFLICT, outcome.action)
        assertTrue("Geology from b" in b.topics() && "Chemistry from a" !in b.topics())
        val conflict = b.engine.status.value.conflicts.single()

        b.engine.resolve(conflict.deviceId, conflict.syncId, KeepVersion.REMOTE)
        assertTrue("Chemistry from a" in b.topics() && "Geology from b" !in b.topics())
        assertTrue(File(b.dir, "workspaces/$FOLDER/sync-backups").list().orEmpty().isNotEmpty())
        a.stop()
        b.stop()
    }

    @Test
    fun aWorkspaceOfFiftyMegabytesTravelsInTimeAndAnUnchangedOneIsQuick() = test {
        val (a, b) = pairedDevices()
        (a.core as DefaultCoreApi).close()
        val driver = writableDriver(File(a.dir, "workspaces/$FOLDER/workspace.db").path)
        driver.execute(null, "CREATE TABLE pad (data BLOB)", 0)
        repeat(PAD_ROWS) { driver.execute(null, "INSERT INTO pad VALUES (randomblob(1048576))", 0) }
        driver.close()
        a.rename("Chemistry", "Chemistry big")
        val started = System.nanoTime()
        assertEquals(SyncAction.PULLED, b.engine.syncNow().single().workspaces.single().action)
        val big = (System.nanoTime() - started) / NANOS_PER_MS
        assertTrue(big < BIG_LIMIT_MS, "50 MB took $big ms")

        val again = System.nanoTime()
        assertEquals(SyncAction.NOTHING, b.engine.syncNow().single().workspaces.single().action)
        val quick = (System.nanoTime() - again) / NANOS_PER_MS
        assertTrue(quick < QUICK_LIMIT_MS, "an unchanged workspace took $quick ms")
        println("SYNC-TIMING big=$big ms unchanged=$quick ms")
        a.stop()
        b.stop()
    }

    @Test
    fun aTypedCodeAndTheAddressPairTwoDevicesOverRealTls() = test {
        val aDir = copyFixtureDataDir("practice", FOLDER).also {
            File(it, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
        }
        val a = Device(aDir, "a", scope)
        val b = Device(copyFixtureDataDir("practice", FOLDER), "b", scope)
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
        val stranger = Device(copyFixtureDataDir("practice", FOLDER), "c", scope)
        stranger.engine.setEnabled(true)
        val strangerPort = checkNotNull(stranger.engine.status.value.port)
        assertFailsWith<java.io.IOException> { b.engine.setAddress(a.identity.deviceId, "127.0.0.1", strangerPort) }
        assertEquals(port, b.state.paired().single().address?.port)
        stranger.stop()
        a.stop()
        b.stop()
    }

    @Test
    fun theStateLivesOutsideTheExchangedDatabases() = test {
        val (a, b) = pairedDevices()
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
