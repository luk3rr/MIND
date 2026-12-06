/*
 * Filename: BackupIdentityTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.sync.SyncAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val WAIT_MS = 10_000L
private const val POLL_MS = 50L
private const val RENAMED = "Chemistry only in the original"

private fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data

private class Bytes : ByteSink {
    private val out = ByteArrayOutputStream()

    override suspend fun write(bytes: ByteArray, length: Int) = out.write(bytes, 0, length)

    fun source() = object : ByteSource {
        private val input = ByteArrayInputStream(out.toByteArray())

        override suspend fun read(buffer: ByteArray): Int = input.read(buffer)

        override fun close() = Unit
    }
}

/** A backup imported next to its original is a workspace of its own for synchronization too. */
class BackupIdentityTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val folders = mutableListOf<File>()

    @AfterTest
    fun remove() {
        // The engine may still be writing its history; wait for it so nothing reappears after the delete.
        runBlocking {
            scope.coroutineContext[Job]?.cancelAndJoin()
        }
        folders.forEach { it.deleteRecursively() }
    }

    private fun fresh(): File = copyFixtureDataDir("practice", DEVICE_FOLDER).also {
        File(it, com.luk3rr.mind.core.store.FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
        folders += it
    }

    private suspend fun Device.importOwnBackup(): WorkspaceInfo {
        val backup = Bytes()
        core.backup.export(1, backup).data()
        return core.backup.import(backup.source()).data()
    }

    @Test
    fun anImportedBackupGetsAnIdentityOfItsOwn() = runBlocking {
        val device = Device(fresh(), "a", scope)
        val original = device.engine.syncIdOf(1)
        val first = device.importOwnBackup()
        val second = device.importOwnBackup()
        val ids = listOf(original, device.engine.syncIdOf(first.id), device.engine.syncIdOf(second.id))
        assertEquals(3, ids.toSet().size, "every workspace has its own identity: $ids")
        assertEquals(original, device.engine.syncIdOf(1), "the original keeps its identity")
        device.stop()
    }

    @Test
    fun aBackupOfAWorkspaceThatIsGoneKeepsItsIdentity() = runBlocking {
        val device = Device(fresh(), "a", scope)
        val original = device.engine.syncIdOf(1)
        val backup = Bytes()
        device.core.backup.export(1, backup).data()
        device.core.workspaces.create(com.luk3rr.mind.core.contract.WorkspaceCreateInput("Other")).data()
        device.core.workspaces.delete(com.luk3rr.mind.core.contract.WorkspaceDeleteInput(1)).data()
        val restored = device.core.backup.import(backup.source()).data()
        assertEquals(original, device.engine.syncIdOf(restored.id))
        device.stop()
    }

    @Test
    fun incrementalExchangeKeepsTheOriginalAndTheImportApart() = runBlocking {
        val aDir = fresh()
        val first = Device(aDir, "a", scope)
        val originalId = first.engine.syncIdOf(1)
        first.stop()
        val bDir = scratchFolder("mind-backup-identity-").also { folders += it }
        aDir.copyRecursively(bDir, true)
        forgetWhoItWas(bDir)
        val a = Device(aDir, "a", scope)
        val b = Device(bDir, "b", scope)
        val copy = a.importOwnBackup()
        val copyId = a.engine.syncIdOf(copy.id)
        assertNotEquals(originalId, copyId)
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        b.engine.pair(a.engine.offerPairing().qrText)
        for (id in listOf(originalId, copyId)) {
            a.engine.link(b.identity.deviceId, id, true)
            b.engine.link(a.identity.deviceId, id, true)
        }
        val outcome = b.engine.syncNow(a.identity.deviceId).single()
        assertEquals(2, outcome.workspaces.size, "two workspaces are exchanged: $outcome")

        assertEquals(setOf(originalId, copyId), outcome.workspaces.map { it.syncId }.toSet())
        val received = (b.core as DefaultCoreApi).syncCatalog.list().filter { it.id != 1 }
        assertEquals(1, received.size, "the import arrives as a workspace of its own on the other device")
        assertEquals(a.topicsOf(copy.id), b.topicsOf(received.single().id))

        // Both are now in step, each by its own identity: nothing is left to exchange for either.
        val again = b.engine.syncNow(a.identity.deviceId).single()
        assertEquals(
            mapOf(originalId to SyncAction.NOTHING, copyId to SyncAction.NOTHING),
            again.workspaces.associate { it.syncId to it.action },
            "$again",
        )

        // A change made only in the original reaches the other device, and the import stays as it was. The first
        // exchange asked each side to pull in the background, so that pull may carry the change before this call
        // does: no round is expected to be the one that pulls, only the end state and what each round may touch.
        a.rename("Chemistry", RENAMED)
        val rounds = mutableListOf<Map<String, SyncAction>>()
        val until = System.currentTimeMillis() + WAIT_MS
        do {
            val round = b.engine.syncNow(a.identity.deviceId).single()
            rounds += round.workspaces.associate { it.syncId to it.action }
            delay(POLL_MS)
        } while (RENAMED !in b.topicsOf(1) && System.currentTimeMillis() < until)
        assertTrue(RENAMED in b.topicsOf(1), "the original never received the rename: $rounds")
        assertTrue(rounds.all { it[originalId] in setOf(SyncAction.PULLED, SyncAction.NOTHING) }, "$rounds")
        assertTrue(rounds.all { it[copyId] == SyncAction.NOTHING }, "the import was exchanged: $rounds")
        assertTrue(RENAMED !in b.topicsOf(received.single().id), "the rename reached the import: $rounds")
        assertTrue(RENAMED !in a.topicsOf(copy.id), "the rename reached the import here: $rounds")
        a.stop()
        b.stop()
    }
}
