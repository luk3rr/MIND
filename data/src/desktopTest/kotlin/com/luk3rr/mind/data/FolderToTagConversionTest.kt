/*
 * Filename: FolderToTagConversionTest.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val CONVERSION = "0016_folders_to_tags.sql"

/** The conversion of the folders of the materials into tags. */
class FolderToTagConversionTest {
    private val root = scratchFolder("mind-folder-to-tag")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private val before = GeneratedMigrations.workspace.takeWhile { it.id != CONVERSION }

    /** 400 materials: in "Ética", in a folder joined into it, in a deleted folder, or in none. */
    private fun previous(): File {
        val database = File(root, "data/workspaces/w/workspace.db")
        database.parentFile.mkdirs()
        migrateFile(database, before)
        database.runSql(
            "INSERT INTO material_folder (name) VALUES ('Ética Ação')",
            "INSERT INTO material_folder (name, deleted_at, merged_into) SELECT 'ética ação 2', " +
                "'2026-01-01T00:00:00.000Z', uid FROM material_folder WHERE id = 1",
            "INSERT INTO material_folder (name, deleted_at) VALUES ('Gone', '2026-01-01T00:00:00.000Z')",
            "INSERT INTO material (title, kind, filename, stored_path, status, job_id, created_at, folder_id) " +
                "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 400) " +
                "SELECT 'M' || i, 'text', 'm.txt', 'files/' || i || '/m.txt', 'indexed', i, " +
                "'2026-01-01T10:00:00.000Z', CASE i % 4 WHEN 0 THEN NULL ELSE i % 4 END FROM n",
        )
        return database
    }

    @Test
    fun everyMaterialInAFolderGetsItsTagAndACopyIsKeptBefore() = runBlocking {
        val database = previous()
        val materials = database.sqlTexts("SELECT title || kind || filename FROM material ORDER BY id")

        BundledStoreFactory().migrate(File(root, "data").path, "w", STAMP)

        assertEquals(materials, database.sqlTexts("SELECT title || kind || filename FROM material ORDER BY id"))
        assertEquals(listOf("200"), database.sqlTexts("SELECT count(*) FROM material_tag WHERE title = 'Ética Ação'"))
        assertEquals(listOf("200"), database.sqlTexts("SELECT count(*) FROM material_tag"))
        assertEquals(
            listOf("200"),
            database.sqlTexts(
                "SELECT count(*) FROM material_tag t JOIN material m ON m.id = t.material_id " +
                    "WHERE t.uid = m.uid || ':' || '${"Ética Ação".lowercase()}'",
            ),
        )
        assertEquals(listOf("0"), database.sqlTexts("SELECT count(*) FROM material WHERE folder_id IS NOT NULL"))
        assertEquals(listOf("0"), database.sqlTexts("SELECT count(*) FROM live_material_folder"))
        assertEquals(listOf("ok"), database.sqlTexts("PRAGMA integrity_check"))
        val copy = File(database.parentFile, FORMAT_BACKUPS).listFiles().orEmpty().single()
        assertEquals(listOf("300"), copy.sqlTexts("SELECT count(*) FROM material WHERE folder_id IS NOT NULL"))
        assertEquals(listOf("0"), copy.sqlTexts("SELECT count(*) FROM material_tag"))
    }
}
