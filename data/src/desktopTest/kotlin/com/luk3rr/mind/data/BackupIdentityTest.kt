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

        a.rename("Chemistry", "Chemistry only in the original")
        // A slower machine may need another round; the import must stay untouched in every one.
        val rounds = mutableListOf<Map<String, SyncAction>>()
        val until = System.currentTimeMillis() + WAIT_MS
        while (rounds.none { it[originalId] == SyncAction.PULLED } && System.currentTimeMillis() < until) {
            val again = b.engine.syncNow(a.identity.deviceId).single()
            rounds += again.workspaces.associate { it.syncId to it.action }
            delay(100)
        }
        assertTrue(rounds.any { it[originalId] == SyncAction.PULLED }, "the original was never pulled: $rounds")
        assertTrue(rounds.all { it[copyId] == SyncAction.NOTHING }, "the import was exchanged: $rounds")
        val received = (b.core as DefaultCoreApi).syncCatalog.list().filter { it.id != 1 }
        assertEquals(1, received.size)
        assertTrue("Chemistry only in the original" in b.topicsOf(1))
        assertTrue("Chemistry only in the original" !in b.topicsOf(received.single().id))
        a.stop()
        b.stop()
    }
}
