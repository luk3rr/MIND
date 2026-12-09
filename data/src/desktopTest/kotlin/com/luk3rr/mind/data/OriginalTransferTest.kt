/*
 * Filename: OriginalTransferTest.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val TRANSFER_WAIT_MS = 10_000L
private const val ORIGINAL_SIZE = 300 * 1024

private fun hexOf(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
    "%02x".format(it)
}

private class Gather : ByteSink {
    val out = ByteArrayOutputStream()

    override fun write(bytes: ByteArray, offset: Int, length: Int) = out.write(bytes, offset, length)
}

/** The files of the originals on disk, and their bytes served over the real TLS transport from a byte on. */
class OriginalTransferTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val folders = mutableListOf<File>()

    @AfterTest
    fun remove() {
        scope.cancel()
        folders.forEach { it.deleteRecursively() }
    }

    private fun scratch(prefix: String) = scratchFolder(prefix).also { folders += it }

    @Test
    fun aDownloadGrowsByItsHashAndTakesItsPlaceOnlyWhenItMatches() = runBlocking<Unit> {
        val dir = scratch("mind-original-parts-")
        val files = FileOriginalFiles(dir.path)
        val bytes = Random(1).nextBytes(ORIGINAL_SIZE)
        val hash = hexOf(bytes)
        files.appendPart("w", hash).use { it.write(bytes, 0, 1000) }
        assertEquals(1000, files.partLength("w", hash))
        files.appendPart("w", hash).use { it.write(bytes, 1000, bytes.size - 1000) }
        assertEquals(listOf(hash), files.parts("w"))
        assertTrue(files.finishPart("w", hash, bytes.size.toLong(), "files/m1/book.pdf"))
        assertContentEquals(bytes, File(dir, "workspaces/w/files/m1/book.pdf").readBytes())
        assertEquals(emptyList(), files.parts("w"))

        // Bytes that are not the file, or a place that is not an original's, never reach the folder.
        files.appendPart("w", hash).use { it.write(ByteArray(bytes.size), 0, bytes.size) }
        assertFalse(files.finishPart("w", hash, bytes.size.toLong(), "files/m2/book.pdf"))
        assertFalse(File(dir, "workspaces/w/files/m2").exists())
        files.appendPart("w", hash).use { it.write(bytes, 0, bytes.size) }
        assertFalse(files.finishPart("w", hash, bytes.size.toLong(), "files/images/book.pdf"))
        assertFalse(files.finishPart("w", hash, bytes.size.toLong(), "../outside.pdf"))
        assertFalse(File(dir, "workspaces/w/files/images").exists())
        assertFailsWith<SyncException> { files.partLength("w", "../../x") }
    }

    @Test
    fun removingTheOriginalOfAnOlderPathTakesOnlyThatFile() = runBlocking<Unit> {
        val dir = scratch("mind-original-remove-")
        val files = FileOriginalFiles(dir.path)
        val workspace = File(dir, "workspaces/w")
        listOf("files/notes.md", "files/m1/a.pdf", "files/images/x.png").forEach {
            File(workspace, it).also { file -> file.parentFile.mkdirs() }.writeText("x")
        }
        files.remove("w", "files/notes.md")
        files.remove("w", "files/images/x.png")
        files.remove("w", "files")
        assertFalse(File(workspace, "files/notes.md").exists())
        assertTrue(File(workspace, "files/m1/a.pdf").isFile)
        assertTrue(File(workspace, "files/images/x.png").isFile)
        files.remove("w", "files/m1/a.pdf")
        assertFalse(File(workspace, "files/m1").exists())
    }

    private suspend fun eventually(what: String, check: () -> Boolean) {
        val until = System.currentTimeMillis() + TRANSFER_WAIT_MS
        while (!runCatching { check() }.getOrDefault(false)) {
            check(System.currentTimeMillis() < until) { "gave up waiting for: $what" }
            delay(50)
        }
    }

    @Test
    fun aPairedDeviceReadsAnOriginalFromAByteOnAndOnlyTheVersionTheRowNames() = runBlocking<Unit> {
        val dir = copyFixtureDataDir("practice", DEVICE_FOLDER).also {
            File(it, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
            folders += it
        }
        val database = File(dir, "workspaces/$DEVICE_FOLDER/workspace.db")
        val path = database.sqlTexts("SELECT stored_path FROM material ORDER BY id").first()
        val bytes = Random(2).nextBytes(ORIGINAL_SIZE)
        val original = File(dir, "workspaces/$DEVICE_FOLDER/$path").also { it.parentFile.mkdirs() }
        original.writeBytes(bytes)
        val other = copyFixtureDataDir("practice", DEVICE_FOLDER).also {
            File(it, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
            folders += it
        }
        val a = Device(dir, "a", scope)
        val b = Device(other, "b", scope)
        try {
            a.engine.setEnabled(true)
            b.engine.setEnabled(true)
            b.engine.pair(a.engine.offerPairing().qrText)
            val hash = hexOf(bytes)
            eventually("the hash of the original") {
                database.sqlTexts("SELECT file_sha256 FROM material").contains(hash)
            }
            val syncId = a.engine.syncIdOf(1)
            val client = TlsPeerClient(
                b.identity,
                PeerAddress("127.0.0.1", checkNotNull(a.engine.status.value.port)),
                a.identity.fingerprint,
            )
            val rest = Gather().also { client.file(syncId, hash, it, from = 1000) }
            assertContentEquals(bytes.copyOfRange(1000, bytes.size), rest.out.toByteArray())
            val whole = Gather().also { client.file(syncId, hash, it) }
            assertContentEquals(bytes, whole.out.toByteArray())

            val missing = assertFailsWith<SyncException> { client.file(syncId, "0".repeat(64), Gather()) }
            assertEquals(SyncErrorCode.FILE_MISSING, missing.code)
            // The file changed after its hash was taken: it is not the version the row names any more.
            original.writeBytes(Random(3).nextBytes(ORIGINAL_SIZE + 1))
            val changed = assertFailsWith<SyncException> { client.file(syncId, hash, Gather()) }
            assertEquals(SyncErrorCode.FILE_MISSING, changed.code)
        } finally {
            a.stop()
            b.stop()
        }
    }
}
