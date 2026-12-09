/*
 * Filename: FolderConversionTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

private const val LAST = "0013_material_folders_tags.sql"

/** The conversion of a workspace of the format before the folders and tags of the materials. */
class FolderConversionTest {
    private val root = scratchFolder("mind-folder-conversion")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private val before = GeneratedMigrations.workspace.takeWhile { it.id != LAST }

    /** A fictional workspace made by the previous revision, with a row of every synced table. */
    private fun previous(name: String): File {
        val database = File(root, "$name/workspace.db")
        database.parentFile.mkdirs()
        migrateFile(database, before)
        database.runSql(*FICTIONAL_ROWS.toTypedArray())
        return database
    }

    private fun File.rows(): Map<String, List<String>> = ALL_SYNCED.associateWith { table ->
        val columns = sqlTexts("SELECT name FROM pragma_table_info('$table')")
            .filterNot { it in setOf("folder_id", "file_sha256", "file_size") }
        sqlTexts("SELECT ${columns.joinToString()} FROM $table ORDER BY 1")
    }

    @Test
    fun everyRowStaysAndEveryMaterialIsInNoFolderWithNoTags() {
        val database = previous("a")
        val rows = database.rows()
        val changes = database.changes()
        migrateFile(database)
        assertEquals(rows, database.rows())
        assertEquals(changes, database.changes())
        assertEquals(listOf("1"), database.sqlTexts("SELECT count(*) FROM material WHERE folder_id IS NULL"))
        assertEquals(listOf("0"), database.sqlTexts("SELECT count(*) FROM material_folder"))
        assertEquals(listOf("0"), database.sqlTexts("SELECT count(*) FROM material_tag"))
        assertEquals(listOf("ok"), database.sqlTexts("PRAGMA integrity_check"))
        assertEquals(emptyList(), database.sqlTexts("PRAGMA foreign_key_check"))
        assertTrue(LAST in database.sqlTexts("SELECT id FROM _migrations"))
    }

    @Test
    fun aCopyOfThePreviousFormatIsKeptBeforeTheConversionAndOnlyThen() = runBlocking {
        val database = previous("data/workspaces/w")
        val rows = database.rows()
        val dir = File(root, "data")
        BundledStoreFactory().migrate(dir.path, "w", STAMP)
        BundledStoreFactory().migrate(dir.path, "w", STAMP)
        val copy = File(database.parentFile, FORMAT_BACKUPS).listFiles().orEmpty().single()
        assertEquals("workspace-2026-03-10T15-00-00.000Z-before-${LAST.removeSuffix(".sql")}.db", copy.name)
        assertEquals(rows, copy.rows())
        assertEquals(before.map { it.id }, copy.sqlTexts("SELECT id FROM _migrations ORDER BY id"))
        assertEquals(listOf("0"), copy.sqlTexts("SELECT count(*) FROM sqlite_master WHERE name = 'material_folder'"))
    }

    @Test
    fun nothingIsConvertedWhenTheCopyCannotBeMade() = runBlocking {
        val database = previous("data/workspaces/w")
        File(database.parentFile, FORMAT_BACKUPS).writeText("in the way")
        assertFails { BundledStoreFactory().migrate(File(root, "data").path, "w", STAMP) }
        assertEquals(before.map { it.id }, database.sqlTexts("SELECT id FROM _migrations ORDER BY id"))
        assertEquals(listOf("0"), database.sqlTexts("SELECT count(*) FROM sqlite_master WHERE name = 'material_tag'"))
    }

    @Test
    fun aConversionThatStopsInTheMiddleLeavesThePreviousFormat() {
        val database = previous("a")
        val rows = database.rows()
        val last = GeneratedMigrations.workspace.first { it.id == LAST }
        val broken = Migration(last.id, last.sql + "\n--> statement-breakpoint\nSELECT * FROM nowhere")
        assertFails { migrateFile(database, before + broken) }
        assertEquals(rows, database.rows())
        assertEquals(
            listOf("0"),
            database.sqlTexts(
                "SELECT count(*) FROM sqlite_master WHERE name LIKE 'material_%'" +
                    " AND name IN ('material_folder', 'material_tag')",
            ),
        )
        assertTrue(database.sqlTexts("SELECT name FROM pragma_table_info('material')").none { it == "folder_id" })
        migrateFile(database)
        assertEquals(rows, database.rows())
    }

    @Test
    fun aDatabaseOfANewerRevisionIsRefusedNotChanged() {
        val database = previous("a")
        migrateFile(database)
        database.runSql("INSERT INTO _migrations (id, applied_at) VALUES ('9999_future.sql', 'x')")
        val rows = database.rows()
        assertFails { migrateFile(database) }
        assertEquals(rows, database.rows())
    }
}
