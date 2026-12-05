/*
 * Filename: SqlAuthoring.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.AuthoringReads
import com.luk3rr.mind.core.store.AuthoringWriter
import com.luk3rr.mind.core.store.NewItem
import com.luk3rr.mind.core.store.PageChunk
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The reads of the items written by hand; one connection, so every call takes the [lock]. */
internal class SqlAuthoringReads(private val driver: SqlDriver, private val lock: Mutex) : AuthoringReads {
    override suspend fun pageChunks(materialId: Int, page: Int?): List<PageChunk> = lock.withLock {
        val where = if (page == null) "page IS NULL" else "page = ?"
        driver.rows(
            "SELECT id, text FROM live_chunk AS chunk WHERE material_id = ? AND $where ORDER BY ordinal",
            listOfNotNull<Any>(materialId, page),
        ) { with(Columns(it)) { PageChunk(checkNotNull(int()), checkNotNull(text())) } }
    }

    override suspend fun authoredRun(origin: String, materialId: Int?): Int? = lock.withLock {
        val where = if (materialId == null) "material_id IS NULL" else "material_id = ?"
        driver.rows(
            "SELECT id FROM live_generation_run AS generation_run WHERE kind = ? AND $where LIMIT 1",
            listOfNotNull<Any>(origin, materialId),
        ) { Columns(it).int() }.firstOrNull()
    }
}

/** The writes of the items written by hand, inside the transaction the store opens. */
internal class SqlAuthoringWriter(private val driver: SqlDriver) : AuthoringWriter {
    override fun insertAuthoredRun(origin: String, materialId: Int?, finishedAt: String): Int {
        driver.run(
            "INSERT INTO generation_run (kind, subtype, material_id, model, requested, status, finished_at, " +
                "created_at) VALUES (?, ?, ?, '-', 0, 'done', ?, ?)",
            listOf(origin, origin, materialId, finishedAt, finishedAt),
        )
        return lastId()
    }

    override fun insertItem(item: NewItem): Int {
        driver.run(
            "INSERT INTO item (run_id, kind, subtype, payload_json, status, topic_id, chunk_id, source_title, " +
                "source_page, quote, origin, created_at, approved_at) " +
                "VALUES (?, ?, ?, ?, 'approved', ?, ?, ?, ?, ?, ?, ?, ?)",
            listOf(
                item.runId, item.kind, item.subtype, item.payloadJson, item.topicId, item.chunkId,
                item.sourceTitle, item.sourcePage, item.quote, item.origin, item.at, item.at,
            ),
        )
        return lastId()
    }

    private fun lastId(): Int = checkNotNull(driver.rows("SELECT last_insert_rowid()") { Columns(it).int() }.first())
}
