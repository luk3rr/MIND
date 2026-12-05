/*
 * Filename: SqlGeneration.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.FailedChunk
import com.luk3rr.mind.core.store.GenerationReads
import com.luk3rr.mind.core.store.GenerationWriter
import com.luk3rr.mind.core.store.NewDraft
import com.luk3rr.mind.core.store.NewRun
import com.luk3rr.mind.core.store.RunCounts
import com.luk3rr.mind.core.store.SourceChunkRow
import com.luk3rr.mind.core.store.TopicName
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val CHUNKS = "SELECT c.id, c.material_id, m.title, c.page, c.section, c.text, c.role, c.unit " +
    "FROM live_chunk c INNER JOIN live_material m ON m.id = c.material_id WHERE "

private const val CARD_FAILURES = "SELECT i.chunk_id, COUNT(*) FROM live_item i " +
    "INNER JOIN live_review_log r ON r.item_id = i.id WHERE i.topic_id = ? AND i.status = 'approved' " +
    "AND r.rating = 1 AND i.chunk_id IS NOT NULL GROUP BY i.chunk_id"

private const val QUESTION_FAILURES = "SELECT i.chunk_id, COUNT(*) FROM live_item i " +
    "INNER JOIN attempt a ON a.item_id = i.id WHERE i.topic_id = ? AND i.status = 'approved' " +
    "AND a.correct = 0 AND i.chunk_id IS NOT NULL GROUP BY i.chunk_id"

private const val OF_MATERIAL = "(chunk_id IN (SELECT id FROM live_chunk AS chunk WHERE material_id = ?) " +
    "OR run_id IN (SELECT id FROM live_generation_run AS generation_run WHERE material_id = ?))"

private fun chunkOf(cursor: SqlCursor): SourceChunkRow = with(Columns(cursor)) {
    SourceChunkRow(
        id = checkNotNull(int()),
        materialId = checkNotNull(int()),
        materialTitle = checkNotNull(text()),
        page = int(),
        section = text(),
        text = checkNotNull(text()),
        role = text(),
        unit = int(),
    )
}

private fun firstText(cursor: SqlCursor) = checkNotNull(Columns(cursor).text())

private fun failureOf(cursor: SqlCursor) = with(Columns(cursor)) {
    FailedChunk(checkNotNull(int()), checkNotNull(int()))
}

/** The reads of the generation; one connection, so every call takes the [lock]. */
internal class SqlGenerationReads(private val driver: SqlDriver, private val lock: Mutex) : GenerationReads {
    private suspend fun <T> rows(sql: String, params: List<Any?> = emptyList(), map: (SqlCursor) -> T): List<T> =
        lock.withLock { driver.rows(sql, params, map) }

    override suspend fun sourceChunks(materialId: Int, pageFrom: Int?, pageTo: Int?): List<SourceChunkRow> {
        val clauses = listOfNotNull(
            "c.material_id = ?",
            pageFrom?.let { "c.page >= ?" },
            pageTo?.let { "c.page <= ?" },
        )
        return rows(
            CHUNKS + clauses.joinToString(" AND ") + " ORDER BY c.ordinal",
            listOfNotNull(materialId, pageFrom, pageTo),
            ::chunkOf,
        )
    }

    override suspend fun sourceChunksById(ids: List<Int>): List<SourceChunkRow> {
        if (ids.isEmpty()) return emptyList()
        val marks = ids.joinToString(",") { "?" }
        return rows("$CHUNKS c.id IN ($marks) ORDER BY c.id", ids) { chunkOf(it).copy(role = null, unit = null) }
    }

    override suspend fun allTopicNames(): List<TopicName> = rows("SELECT id, name FROM live_topic AS topic") {
        with(Columns(it)) { TopicName(checkNotNull(int()), checkNotNull(text())) }
    }

    override suspend fun topTopicNames(limit: Int): List<String> = rows(
        "SELECT t.name FROM live_topic t LEFT JOIN live_item i ON i.topic_id = t.id AND i.status <> 'discarded' " +
            "GROUP BY t.id ORDER BY COUNT(i.id) DESC, t.name LIMIT ?",
        listOf(limit),
        ::firstText,
    )

    override suspend fun itemPayloads(kind: String, subtype: String?): List<String> = rows(
        "SELECT payload_json FROM live_item AS item WHERE kind = ? AND status <> 'discarded'" +
            subtype?.let { " AND subtype = ?" }.orEmpty(),
        listOfNotNull(kind, subtype),
        ::firstText,
    )

    override suspend fun approvedPayloads(kind: String, materialId: Int?, topicId: Int?, limit: Int): List<String> {
        val scope = if (topicId != null) "topic_id = ?" else OF_MATERIAL
        val values = if (topicId != null) listOf<Any?>(topicId) else listOf(materialId, materialId)
        return rows(
            "SELECT payload_json FROM live_item AS item WHERE status = 'approved' AND kind = ? AND $scope " +
                "ORDER BY id DESC LIMIT ?",
            listOf<Any?>(kind) + values + limit,
            ::firstText,
        )
    }

    override suspend fun failedChunks(topicId: Int): List<FailedChunk> =
        rows(CARD_FAILURES, listOf(topicId), ::failureOf) + rows(QUESTION_FAILURES, listOf(topicId), ::failureOf)

    override suspend fun topicChunkIds(topicId: Int): List<Int> = rows(
        "SELECT DISTINCT chunk_id FROM live_item AS item WHERE topic_id = ? AND status <> 'discarded' " +
            "AND chunk_id IS NOT NULL ORDER BY chunk_id",
        listOf(topicId),
    ) { checkNotNull(Columns(it).int()) }

    override suspend fun topicPayloads(topicId: Int, limit: Int): List<String> = rows(
        "SELECT payload_json " +
            "FROM live_item AS item WHERE topic_id = ? AND status <> 'discarded' ORDER BY id DESC LIMIT ?",
        listOf(topicId, limit),
        ::firstText,
    )
}

/** The writes of the generation, inside the transaction the store opens. */
internal class SqlGenerationWriter(private val driver: SqlDriver) : GenerationWriter {
    private fun lastId(): Int = checkNotNull(driver.rows("SELECT last_insert_rowid()") { Columns(it).int() }.first())

    private fun update(runId: Int, sets: String, vararg values: Any?) =
        driver.run("UPDATE generation_run SET $sets WHERE id = ?", values.toList() + runId)

    override fun insertRun(run: NewRun): Int {
        driver.run(
            "INSERT INTO generation_run (kind, subtype, material_id, page_from, page_to, topic_id, model, " +
                "requested, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'queued', ?)",
            listOf(
                run.kind, run.subtype, run.materialId, run.pageFrom, run.pageTo, run.topicId, run.model,
                run.requested, run.createdAt,
            ),
        )
        return lastId()
    }

    override fun setRunJob(runId: Int, jobId: Int) = update(runId, "job_id = ?", jobId)

    override fun setRunStatus(runId: Int, status: String) = update(runId, "status = ?", status)

    override fun setRunAnalyzed(runId: Int) = update(runId, "with_analysis = 1")

    override fun setRunRounds(runId: Int, rounds: Int) = update(runId, "rounds = ?", rounds)

    override fun finishRun(runId: Int, status: String, errorCode: String?, errorDetail: String?, at: String) = update(
        runId,
        "status = ?, error_code = ?, error_detail = ?, finished_at = ?",
        status,
        errorCode,
        errorDetail,
        at,
    )

    override fun saveRunCounts(runId: Int, counts: RunCounts) = update(
        runId,
        "generated = ?, discarded_no_source = ?, discarded_invalid = ?, discarded_duplicate = ?, " +
            "discarded_unsupported = ?, discarded_out_of_scope = ?, cost_usd = ?, discard_log = ?",
        counts.generated,
        counts.discardedNoSource,
        counts.discardedInvalid,
        counts.discardedDuplicate,
        counts.discardedUnsupported,
        counts.discardedOutOfScope,
        counts.costUsd,
        counts.discardLog,
    )

    override fun insertDraft(draft: NewDraft): Int {
        driver.run(
            "INSERT INTO item (run_id, kind, subtype, payload_json, status, topic_id, chunk_id, source_title, " +
                "source_page, quote, created_at) VALUES (?, ?, ?, ?, 'draft', ?, ?, ?, ?, ?, ?)",
            listOf(
                draft.runId, draft.kind, draft.subtype, draft.payloadJson, draft.topicId, draft.chunkId,
                draft.sourceTitle, draft.sourcePage, draft.quote, draft.createdAt,
            ),
        )
        return lastId()
    }
}
