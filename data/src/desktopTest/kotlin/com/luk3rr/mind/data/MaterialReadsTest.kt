/*
 * Filename: MaterialReadsTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTime

private const val EXTRA_MATERIALS = 5_000
private val LIMIT = 500.milliseconds

/** The query of the list of materials as it was before the folders and tags: what the new reads must still say. */
private const val PREVIOUS_LIST =
    "SELECT m.id, m.title, m.kind, m.filename, m.stored_path, m.status, m.page_count, m.char_count, " +
        "m.ocr_confidence, m.job_id, m.error_code, m.error_detail, m.source_url, m.subject_user, " +
        "m.subject_inferred, m.analyzed_at, m.created_at, " +
        "ij.state, ij.progress, ij.error_code, ij.error_detail, " +
        "aj.state, aj.progress, aj.error_code, aj.error_detail, " +
        "(SELECT COUNT(*) FROM live_chunk c WHERE c.material_id = m.id) " +
        "FROM live_material m LEFT JOIN job ij ON ij.id = m.job_id LEFT JOIN job aj ON aj.id = m.analysis_job_id " +
        "ORDER BY m.id DESC"

/** The reads of the library over a large invented workspace give what they gave before, and in time. */
class MaterialReadsTest {
    private val root = scratchFolder("mind-reads")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    @Test
    fun theListOfMaterialsSaysWhatItSaidBeforeAndIsFastWithManyFoldersAndTags() {
        val database = File(root, "workspace.db")
        migrateFile(database)
        fillLarge(database)
        database.runSql(
            "WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < $EXTRA_MATERIALS) " +
                "INSERT INTO material (title, kind, filename, stored_path, status, created_at) " +
                "SELECT 'More ' || n, 'text', 'a.txt', 'files/x/' || n, 'indexed', '2026-02-01T00:00:00.000Z' FROM s",
            "INSERT INTO material_folder (name) VALUES ('Folder 1'), ('Folder 2'), ('Folder 3')",
            "UPDATE material SET folder_id = 1 + id % 3 WHERE id % 4 <> 0",
            "INSERT INTO material_tag (uid, material_id, title, created_at) " +
                "SELECT uid || ':t' || (id % 5), id, 'T' || (id % 5), '2026-02-01T00:00:00.000Z' FROM material",
        )
        val driver = writableDriver(database.path)
        try {
            val expected = driver.rows(PREVIOUS_LIST) { cursor -> (0 until FIRST_COLUMNS).map { cursor.getString(it) } }
            val reads = SqlLibraryReads(driver, Mutex())
            val elapsed = measureTime {
                val rows = runBlocking { reads.materials() }
                assertEquals(expected.size, rows.size)
                assertEquals(expected.map { it[0] }, rows.map { it.id.toString() })
                assertEquals(expected.map { it[1] }, rows.map { it.title })
                assertEquals(expected.map { it[16] }, rows.map { it.createdAt })
                assertTrue(rows.all { it.tags.size == 1 })
                assertTrue(rows.any { it.folderId != null } && rows.any { it.folderId == null })
            }
            assertTrue(elapsed < LIMIT, "listing took $elapsed")
        } finally {
            driver.close()
        }
    }

    private companion object {
        const val FIRST_COLUMNS = 17
    }
}
