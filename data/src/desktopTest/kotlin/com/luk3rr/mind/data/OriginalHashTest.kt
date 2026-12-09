/*
 * Filename: OriginalHashTest.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ORIGINAL_MIGRATION = "0014_material_original.sql"
private const val CONVERTED_AT = "2026-03-10T15:00:00.000Z"
private const val HASH_WAIT_MS = 10_000L

private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
    "%02x".format(it)
}

/** The hash and size of the original files in the rows of the materials, and their conversion. */
class OriginalHashTest {
    private val root = scratchFolder("mind-original-hash")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val folders = mutableListOf(root)

    @AfterTest
    fun remove() {
        scope.cancel()
        folders.forEach { it.deleteRecursively() }
    }

    private val before = GeneratedMigrations.workspace.takeWhile { it.id != ORIGINAL_MIGRATION }

    private fun previous(name: String): File {
        val database = File(root, "$name/workspace.db")
        database.parentFile.mkdirs()
        migrateFile(database, before)
        database.runSql(*FICTIONAL_ROWS.toTypedArray())
        return database
    }

    private fun File.rows(): Map<String, List<String>> = ALL_SYNCED.associateWith { table ->
        val columns = sqlTexts("SELECT name FROM pragma_table_info('$table')")
            .filterNot { it == "file_sha256" || it == "file_size" }
        sqlTexts("SELECT ${columns.joinToString()} FROM $table ORDER BY 1")
    }

    @Test
    fun theConversionKeepsEveryRowNotesNoChangeAndKeepsACopyFirst() = runBlocking {
        val database = previous("data/workspaces/w")
        val rows = database.rows()
        val changes = database.changes()
        BundledStoreFactory().migrate(File(root, "data").path, "w", CONVERTED_AT)
        assertEquals(rows, database.rows())
        assertEquals(changes, database.changes())
        assertEquals(
            listOf("|"),
            database.sqlTexts("SELECT ifnull(file_sha256, '') || '|' || ifnull(file_size, '') FROM material"),
        )
        assertEquals(listOf("ok"), database.sqlTexts("PRAGMA integrity_check"))
        val copy = File(database.parentFile, FORMAT_BACKUPS).listFiles().orEmpty().single()
        assertTrue(copy.name.endsWith("-before-${ORIGINAL_MIGRATION.removeSuffix(".sql")}.db"), copy.name)
        assertEquals(rows, copy.rows())
    }

    @Test
    fun theHashIsAChangeOfTheMaterialAndTheCacheOfThisDeviceIsNot() {
        val database = previous("a")
        migrateFile(database)
        val changes = database.changes()
        database.runSql(
            "INSERT INTO original_local (stored_path, sha256, size, modified_ms) " +
                "VALUES ('files/1/botany.txt', 'h', 1, 2)",
        )
        assertEquals(changes, database.changes())
        database.runSql("UPDATE material SET file_sha256 = 'h', file_size = 1")
        assertEquals("material", database.changes().last().substringBefore('|'))
    }

    private fun fresh(): File = copyFixtureDataDir("practice", DEVICE_FOLDER).also {
        File(it, com.luk3rr.mind.core.store.FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
        folders += it
    }

    private fun Device.database() = File(dir, "workspaces/$DEVICE_FOLDER/workspace.db")

    private fun Device.hashes() = database().sqlTexts(
        "SELECT stored_path || '|' || ifnull(file_sha256, '') || '|' || ifnull(file_size, '') " +
            "FROM material ORDER BY id",
    )

    private suspend fun eventually(what: String, check: () -> Boolean) {
        val until = System.currentTimeMillis() + HASH_WAIT_MS
        while (!runCatching { check() }.getOrDefault(false)) {
            check(System.currentTimeMillis() < until) { "gave up waiting for: $what" }
            delay(50)
        }
    }

    @Test
    fun theDeviceWithTheFilesGivesTheRowsTheirHashAndTheOtherReceivesIt() = runBlocking {
        val aDir = fresh()
        val first = Device(aDir, "a", scope)
        first.engine.syncIdOf(1)
        first.stop()
        val bDir = scratchFolder("mind-original-hash-b-").also { aDir.copyRecursively(it, true) }
        folders += bDir
        forgetWhoItWas(bDir)
        // Only the first device has the originals; the paths are the ones the fixture rows name.
        val paths = Device(aDir, "probe", scope).let { probe ->
            probe.stop()
            File(aDir, "workspaces/$DEVICE_FOLDER/workspace.db")
                .sqlTexts("SELECT stored_path FROM material ORDER BY id")
        }
        val contents = paths.associateWith { "fictional original of $it".toByteArray() }
        contents.forEach { (path, bytes) ->
            File(aDir, "workspaces/$DEVICE_FOLDER/$path").also { it.parentFile.mkdirs() }.writeBytes(bytes)
        }
        val a = Device(aDir, "a", scope)
        val b = Device(bDir, "b", scope)
        try {
            a.engine.setEnabled(true)
            b.engine.setEnabled(true)
            b.engine.pair(a.engine.offerPairing().qrText)
            val expected = paths.map { "$it|${sha256(contents.getValue(it))}|${contents.getValue(it).size}" }
            eventually("the hashes on a") { a.hashes() == expected }
            eventually("the hashes on b") {
                runBlocking { b.engine.syncNow(a.identity.deviceId) }
                b.hashes() == expected
            }
            // Nothing changed in the files: starting again records nothing new.
            val seq = a.database().sqlTexts("SELECT last_seq FROM writer")
            a.engine.setEnabled(false)
            a.engine.setEnabled(true)
            delay(500)
            assertEquals(seq, a.database().sqlTexts("SELECT last_seq FROM writer"))
            assertEquals(paths.size.toString(), a.database().sqlTexts("SELECT count(*) FROM original_local").single())
        } finally {
            a.stop()
            b.stop()
        }
    }
}
