/*
 * Filename: OriginalSyncTest.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.sync.FileStage
import com.luk3rr.mind.core.sync.originalKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val ARRIVAL_WAIT_MS = 20_000L

/** The originals of the materials go to the paired devices by themselves, between real devices and databases. */
@Suppress("TooManyFunctions") // the helpers of real devices and their folders
class OriginalSyncTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val folders = mutableListOf<File>()
    private val devices = mutableListOf<Device>()

    @AfterTest
    fun remove() {
        devices.forEach { it.stop() }
        scope.cancel()
        folders.forEach { it.deleteRecursively() }
    }

    /** A first device with the fixture workspace (linked once) and [copies] more with the same rows and no files. */
    private fun folders(copies: Int): List<File> {
        val first = copyFixtureDataDir("practice", DEVICE_FOLDER).also {
            File(it, com.luk3rr.mind.core.store.FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
            folders += it
        }
        Device(first, "a", scope).also { runBlocking { it.engine.syncIdOf(1) } }.stop()
        return listOf(first) + (1..copies).map { index ->
            scratchFolder("mind-original-sync-$index-").also {
                first.copyRecursively(it, true)
                forgetWhoItWas(it)
                folders += it
            }
        }
    }

    private fun start(dir: File, name: String) = Device(dir, name, scope).also { devices += it }

    private fun File.paths() = File(this, "workspaces/$DEVICE_FOLDER/workspace.db")
        .sqlTexts("SELECT id || '|' || stored_path FROM material WHERE deleted_at IS NULL ORDER BY id")
        .map { it.substringBefore('|').toInt() to it.substringAfter('|') }

    private fun File.original(path: String) = File(this, "workspaces/$DEVICE_FOLDER/$path")

    private fun File.write(path: String, text: String) = original(path).also { it.parentFile.mkdirs() }.writeText(text)

    private fun File.text(path: String) = original(path).takeIf { it.isFile }?.readText()

    private suspend fun eventually(what: String, check: suspend () -> Boolean) {
        val until = System.currentTimeMillis() + ARRIVAL_WAIT_MS
        while (!runCatching { check() }.getOrDefault(false)) {
            check(System.currentTimeMillis() < until) { "gave up waiting for: $what" }
            delay(100)
        }
    }

    /** Gives the row of [path] a new original on the device of [dir], as a new version of the file would. */
    private suspend fun newVersion(device: Device, path: String, text: String) {
        device.dir.write(path, text)
        File(device.dir, "workspaces/$DEVICE_FOLDER/workspace.db")
            .runSql("UPDATE material SET file_sha256 = NULL, file_size = NULL WHERE stored_path = '$path'")
        device.engine.setEnabled(false)
        device.engine.setEnabled(true)
    }

    @Test
    fun theOriginalsArriveADeletionRemovesOneANewVersionReplacesItAndAPauseHoldsThem() = runBlocking<Unit> {
        val (aDir, bDir) = folders(1)
        val paths = aDir.paths()
        check(paths.size >= 3) { "the fixture needs three materials" }
        paths.forEach { (id, path) -> aDir.write(path, "fictional original $id") }
        val a = start(aDir, "a")
        val b = start(bDir, "b")
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        b.engine.pair(a.engine.offerPairing().qrText)
        val pull = suspend { b.engine.syncNow(a.identity.deviceId) }

        eventually("every original on b") {
            pull()
            paths.all { (id, path) -> bDir.text(path) == "fictional original $id" }
        }
        eventually("an empty queue on b") { b.engine.files.value.files.isEmpty() }

        // A material deleted on a takes its original away from b.
        val (deletedId, deletedPath) = paths[0]
        check(a.core.openWorkspace(1) is Result.Ok)
        val deleted = a.core.library.delete(MaterialIdInput(1, deletedId))
        check(deleted is Result.Ok) { deleted.toString() }
        assertFalse(aDir.original(deletedPath).exists())
        eventually("the original of the deleted material gone from b") {
            pull()
            !bDir.original(deletedPath).exists()
        }
        paths.drop(1).forEach { (id, path) -> assertEquals("fictional original $id", bDir.text(path)) }

        // A new version of a file on a replaces the one on b.
        val (_, changedPath) = paths[1]
        newVersion(a, changedPath, "second version")
        eventually("the second version on b") {
            pull()
            bDir.text(changedPath) == "second version"
        }

        // Paused, b learns of a third version but does not fetch it; resumed, it does.
        val (pausedId, pausedPath) = paths[2]
        b.engine.setPaused(true)
        newVersion(a, pausedPath, "third version")
        val key = originalKey(1, pausedId)
        eventually("the third version waiting on b") {
            pull()
            b.engine.files.value.files.any { it.key == key && it.stage == FileStage.QUEUED }
        }
        delay(500)
        assertEquals("fictional original $pausedId", bDir.text(pausedPath))
        assertFalse(b.engine.files.value.active)
        b.engine.setPaused(false)
        eventually("the third version on b") { bDir.text(pausedPath) == "third version" }
        assertTrue(File(bDir, "workspaces/$DEVICE_FOLDER/files/.incoming").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun aDeviceThatOnlyKnowsTheSecondGetsTheOriginalsFromIt() = runBlocking<Unit> {
        val (aDir, bDir, cDir) = folders(2)
        val paths = aDir.paths()
        paths.forEach { (id, path) -> aDir.write(path, "fictional original $id") }
        val a = start(aDir, "a")
        val b = start(bDir, "b")
        val c = start(cDir, "c")
        listOf(a, b, c).forEach { it.engine.setEnabled(true) }
        b.engine.pair(a.engine.offerPairing().qrText)
        c.engine.pair(b.engine.offerPairing().qrText)

        eventually("every original on b") {
            b.engine.syncNow(a.identity.deviceId)
            paths.all { (id, path) -> bDir.text(path) == "fictional original $id" }
        }
        eventually("every original on c, from b") {
            c.engine.syncNow(b.identity.deviceId)
            paths.all { (id, path) -> cDir.text(path) == "fictional original $id" }
        }
    }

    @Test
    fun turningSynchronizationOffEmptiesTheQueueAndKeepsWhatArrived() = runBlocking<Unit> {
        val (aDir, bDir) = folders(1)
        val paths = aDir.paths()
        paths.forEach { (id, path) -> aDir.write(path, "fictional original $id") }
        val a = start(aDir, "a")
        val b = start(bDir, "b")
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        b.engine.pair(a.engine.offerPairing().qrText)
        b.engine.setPaused(true)
        eventually("the originals waiting on b") {
            b.engine.syncNow(a.identity.deviceId)
            b.engine.files.value.files.size == paths.size
        }
        b.engine.setEnabled(false)
        assertTrue(b.engine.files.value.files.isEmpty())
        paths.forEach { (_, path) -> assertFalse(bDir.original(path).exists()) }
    }

    @Test
    fun theLibraryTellsWhichOriginalsAreNotOnThisDevice() = runBlocking<Unit> {
        val (aDir) = folders(0)
        val paths = aDir.paths()
        val (firstId, firstPath) = paths.first()
        aDir.write(firstPath, "fictional original")
        val a = start(aDir, "a")
        check(a.core.openWorkspace(1) is Result.Ok)
        val missing = a.core.library.missingOriginals(com.luk3rr.mind.core.contract.WorkspaceOnlyInput(1))
        check(missing is Result.Ok)
        assertEquals(paths.map { it.first }.filter { it != firstId }.sorted(), missing.data.materialIds.sorted())
    }
}
