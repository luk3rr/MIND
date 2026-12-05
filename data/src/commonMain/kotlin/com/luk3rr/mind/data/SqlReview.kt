/*
 * Filename: SqlReview.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.ReviewReads
import com.luk3rr.mind.core.store.ReviewRow
import com.luk3rr.mind.core.store.ReviewWriter
import com.luk3rr.mind.core.store.RunRow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val RUN_COLUMNS =
    "SELECT r.id, r.kind, r.subtype, r.material_id, r.page_from, r.page_to, r.topic_id, r.model, r.requested, " +
        "r.generated, r.discarded_no_source, r.discarded_invalid, r.discarded_duplicate, r.discarded_unsupported, " +
        "r.discarded_out_of_scope, r.rounds, r.with_analysis, r.approved, r.approved_unedited, " +
        "r.discarded_review, r.cost_usd, r.status, r.discard_log, r.error_code, r.error_detail, r.job_id, " +
        "r.created_at, r.finished_at, j.progress, " +
        "(SELECT COUNT(*) FROM live_item i WHERE i.run_id = r.id AND i.status = 'draft') " +
        "FROM live_generation_run r LEFT JOIN job j ON j.id = r.job_id "

private const val ITEM_COLUMNS =
    "SELECT i.id, i.run_id, i.kind, i.subtype, i.payload_json, i.status, i.topic_id, t.name, i.chunk_id, " +
        "i.source_title, i.source_page, i.quote, i.edited, i.origin, i.created_at, i.approved_at, " +
        "CASE WHEN m.kind = 'pdf' THEN m.id END " +
        "FROM live_item i LEFT JOIN live_topic t ON t.id = i.topic_id LEFT JOIN live_chunk c ON c.id = i.chunk_id " +
        "LEFT JOIN live_material m ON m.id = c.material_id "

private fun runOf(cursor: app.cash.sqldelight.db.SqlCursor): RunRow = with(Columns(cursor)) {
    RunRow(
        id = checkNotNull(int()),
        kind = checkNotNull(text()),
        subtype = checkNotNull(text()),
        materialId = int(),
        pageFrom = int(),
        pageTo = int(),
        topicId = int(),
        model = checkNotNull(text()),
        requested = checkNotNull(int()),
        generated = checkNotNull(int()),
        discardedNoSource = checkNotNull(int()),
        discardedInvalid = checkNotNull(int()),
        discardedDuplicate = checkNotNull(int()),
        discardedUnsupported = checkNotNull(int()),
        discardedOutOfScope = checkNotNull(int()),
        rounds = checkNotNull(int()),
        withAnalysis = checkNotNull(int()) != 0,
        approved = checkNotNull(int()),
        approvedUnedited = checkNotNull(int()),
        discardedReview = checkNotNull(int()),
        costUsd = checkNotNull(real()),
        status = checkNotNull(text()),
        discardLog = checkNotNull(text()),
        errorCode = text(),
        errorDetail = text(),
        jobId = int(),
        createdAt = checkNotNull(text()),
        finishedAt = text(),
        jobProgress = real(),
        pending = checkNotNull(int()),
    )
}

private fun reviewRowOf(cursor: app.cash.sqldelight.db.SqlCursor): ReviewRow = with(Columns(cursor)) {
    ReviewRow(
        id = checkNotNull(int()),
        runId = checkNotNull(int()),
        kind = checkNotNull(text()),
        subtype = checkNotNull(text()),
        payloadJson = checkNotNull(text()),
        status = checkNotNull(text()),
        topicId = int(),
        topicName = text(),
        chunkId = int(),
        sourceTitle = checkNotNull(text()),
        sourcePage = int(),
        quote = checkNotNull(text()),
        edited = checkNotNull(int()) != 0,
        origin = checkNotNull(text()),
        createdAt = checkNotNull(text()),
        approvedAt = text(),
        pdfMaterialId = int(),
    )
}

/** The reads of the review over the bundled SQLite; one connection, so every call takes the [lock]. */
internal class SqlReviewReads(private val driver: SqlDriver, private val lock: Mutex) : ReviewReads {
    override suspend fun run(id: Int): RunRow? = lock.withLock {
        driver.rows(RUN_COLUMNS + "WHERE r.id = ?", listOf(id), ::runOf).firstOrNull()
    }

    override suspend fun reviewableRuns(limit: Int): List<RunRow> = lock.withLock {
        driver.rows(
            RUN_COLUMNS + "WHERE r.kind NOT IN ('notebook', 'manual', 'reader', 'import') ORDER BY r.id DESC LIMIT ?",
            listOf(limit),
            ::runOf,
        )
    }

    override suspend fun reviewItems(runId: Int?, status: String?, limit: Int, offset: Int): List<ReviewRow> =
        lock.withLock {
            val clauses = listOfNotNull(runId?.let { "i.run_id = ?" }, status?.let { "i.status = ?" })
            val where = if (clauses.isEmpty()) "" else "WHERE " + clauses.joinToString(" AND ") + " "
            driver.rows(
                ITEM_COLUMNS + where + "ORDER BY i.id LIMIT ? OFFSET ?",
                listOfNotNull<Any>(runId, status) + listOf(limit, offset),
                ::reviewRowOf,
            )
        }

    override suspend fun reviewItem(id: Int): ReviewRow? = lock.withLock {
        driver.rows(ITEM_COLUMNS + "WHERE i.id = ?", listOf(id), ::reviewRowOf).firstOrNull()
    }

    override suspend fun countItems(runId: Int, status: String): Int = lock.withLock {
        driver.rows(
            "SELECT COUNT(*) FROM live_item AS item WHERE run_id = ? AND status = ?",
            listOf(runId, status),
        ) { checkNotNull(Columns(it).int()) }.first()
    }

    override suspend fun chunkText(chunkId: Int): String? = lock.withLock {
        driver.rows("SELECT text FROM live_chunk AS chunk WHERE id = ?", listOf(chunkId)) {
            Columns(it).text()
        }.firstOrNull()
    }

    override suspend fun topicIdByLowerName(lowerName: String): Int? = lock.withLock {
        driver.rows("SELECT id FROM live_topic AS topic WHERE lower(name) = ?", listOf(lowerName)) { Columns(it).int() }
            .firstOrNull()
    }
}

/** The writes of the review, inside the transaction the store opens. */
internal class SqlReviewWriter(private val driver: SqlDriver) : ReviewWriter {
    override fun setItemStatus(id: Int, status: String, approvedAt: String?) {
        if (approvedAt == null) {
            driver.run("UPDATE item SET status = ? WHERE id = ?", listOf(status, id))
        } else {
            driver.run("UPDATE item SET status = ?, approved_at = ? WHERE id = ?", listOf(status, approvedAt, id))
        }
    }

    override fun recordApproval(itemId: Int, edited: Boolean) {
        driver.run(
            "UPDATE item SET review_approval = ? WHERE id = ?",
            listOf(if (edited) "edited" else "unedited", itemId),
        )
    }

    override fun recordReviewDiscard(itemId: Int, discarded: Boolean) {
        driver.run("UPDATE item SET review_discarded = ? WHERE id = ?", listOf(if (discarded) 1 else 0, itemId))
    }

    override fun updateItem(id: Int, payloadJson: String?, topicId: Int?) {
        if (payloadJson == null) {
            driver.run("UPDATE item SET topic_id = ? WHERE id = ?", listOf(topicId, id))
        } else {
            driver.run(
                "UPDATE item SET payload_json = ?, edited = 1, topic_id = ? WHERE id = ?",
                listOf(payloadJson, topicId, id),
            )
        }
    }

    override fun insertTopic(name: String): Int {
        driver.run("INSERT INTO topic (name) VALUES (?)", listOf(name))
        return checkNotNull(driver.rows("SELECT last_insert_rowid()") { checkNotNull(Columns(it).int()) }.first())
    }
}
