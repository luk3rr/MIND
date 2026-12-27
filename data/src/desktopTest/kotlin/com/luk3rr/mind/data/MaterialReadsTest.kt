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

/** The query of the list of materials as it was before the tags: what the new reads must still say. */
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
    fun theListOfMaterialsSaysWhatItSaidBeforeAndIsFastWithManyTags() {
        val database = File(root, "workspace.db")
        migrateFile(database)
        fillLarge(database)
        database.runSql(
            "WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < $EXTRA_MATERIALS) " +
                "INSERT INTO material (title, kind, filename, stored_path, status, created_at) " +
                "SELECT 'More ' || n, 'text', 'a.txt', 'files/x/' || n, 'indexed', '2026-02-01T00:00:00.000Z' FROM s",
            "INSERT INTO material_tag (uid, material_id, title, created_at) " +
                "SELECT uid || ':t' || (id % 5), id, 'T' || (id % 5), '2026-02-01T00:00:00.000Z' FROM material",
            "INSERT INTO meta (key, value) SELECT 'reader.lastPage.' || uid, id % 9 + 1 FROM material WHERE id % 2 = 0",
        )
        val driver = writableDriver(database.path)
        try {
            val expected = driver.rows(PREVIOUS_LIST) { cursor ->
                (0 until PREVIOUS_COLUMNS).map { cursor.getString(it) }
            }
            val reads = SqlLibraryReads(driver, Mutex())
            val elapsed = measureTime {
                val rows = runBlocking { reads.materials() }
                assertEquals(expected.size, rows.size)
                assertEquals(expected.map { it[0] }, rows.map { it.id.toString() })
                assertEquals(expected.map { it[1] }, rows.map { it.title })
                assertEquals(expected.map { it[6] }, rows.map { it.pageCount?.toString() })
                assertEquals(expected.map { it[16] }, rows.map { it.createdAt })
                assertEquals(expected.map { it[25] }, rows.map { it.chunkCount.toString() })
                assertTrue(rows.all { it.tags.size == 1 })
                assertTrue(rows.all { it.lastPage == (it.id % 9 + 1).takeIf { _ -> it.id % 2 == 0 } })
            }
            assertTrue(elapsed < LIMIT, "listing took $elapsed")
        } finally {
            driver.close()
        }
    }

    private companion object {
        const val PREVIOUS_COLUMNS = 26
    }
}
