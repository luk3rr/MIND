/*
 * Filename: HistorySummary.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal const val NAMES_PER_KIND = 100
private const val NAME_LENGTH = 80

private fun JsonObject.string(name: String) = (this[name] as? JsonPrimitive)?.contentOrNull

private fun RowChange.isDeleted() = values.string("deleted_at") != null

private fun itemKind(row: RowChange) =
    if (row.values.string("kind") == "question") HistoryKind.QUESTION else HistoryKind.CARD

private val KIND_OF_ENTITY = mapOf(
    "material" to HistoryKind.MATERIAL,
    "ink" to HistoryKind.DRAWING,
    "book_ink" to HistoryKind.DRAWING,
    "topic" to HistoryKind.TOPIC,
    "material_folder" to HistoryKind.FOLDER,
    "review_log" to HistoryKind.REVIEW,
    "attempt" to HistoryKind.ANSWER,
    "pretest_attempt" to HistoryKind.ANSWER,
    "chat_message" to HistoryKind.CHAT,
    "study_session" to HistoryKind.STUDY_TIME,
    "book_session" to HistoryKind.STUDY_TIME,
    "page_progress" to HistoryKind.STUDY_TIME,
    "book_progress" to HistoryKind.STUDY_TIME,
    "image" to HistoryKind.IMAGE,
    "meta" to HistoryKind.SETTING,
    "subject" to HistoryKind.SUBJECT,
    "lane" to HistoryKind.LANE,
    "task" to HistoryKind.TASK,
    "marker" to HistoryKind.CATEGORY,
    "collection" to HistoryKind.COLLECTION,
)

/** The kind a row counts as; `null` for rows that only come along with others. */
internal fun kindOf(row: RowChange): HistoryKind? = if (row.entity ==
    "item"
) {
    itemKind(row)
} else {
    KIND_OF_ENTITY[row.entity]
}

private fun payloadText(row: RowChange): String? = runCatching {
    val payload = Json.parseToJsonElement(checkNotNull(row.values.string("payload_json"))) as JsonObject
    payload.string("front") ?: payload.string("statement")
}.getOrNull()

internal fun nameOf(kind: HistoryKind, row: RowChange): String? = when (kind) {
    HistoryKind.MATERIAL, HistoryKind.SUBJECT, HistoryKind.LANE, HistoryKind.TASK, HistoryKind.CATEGORY ->
        row.values.string("title")

    HistoryKind.CARD, HistoryKind.QUESTION -> payloadText(row)

    HistoryKind.TOPIC, HistoryKind.FOLDER, HistoryKind.COLLECTION -> row.values.string("name")

    HistoryKind.CHAT -> row.values.string("question")

    else -> null
}?.replace('\n', ' ')?.take(NAME_LENGTH)

private fun summaryOf(kind: HistoryKind, rows: List<Pair<RowChange, Effect?>>) = KindSummary(
    kind,
    rows.size,
    rows.asSequence()
        .mapNotNull { (row, effect) -> nameOf(kind, row)?.let { NamedChange(it, effect) } }
        .take(NAMES_PER_KIND)
        .toList(),
    if (kind == HistoryKind.REVIEW) rows.mapNotNull { it.first.values.string("item_id") }.distinct().size else 0,
)

private fun summarize(rows: List<Pair<RowChange, Effect?>>, replaced: Int): ExchangeItems {
    val byKind = rows.groupBy { kindOf(it.first) }
    val kinds = HistoryKind.entries.mapNotNull { kind -> byKind[kind]?.let { summaryOf(kind, it) } }
    val other = if (kinds.isEmpty() && rows.isNotEmpty()) listOf(KindSummary(HistoryKind.OTHER, rows.size)) else kinds
    return ExchangeItems(other, replaced)
}

/** What was applied here. */
internal fun itemsOf(merged: Merged.Whole): ExchangeItems =
    summarize(merged.applied.map { it.change to it.effect }, merged.discarded)

/** What is being sent, before the other device says what it did with it. */
internal fun itemsSent(batch: ChangeBatch): ExchangeItems =
    summarize(batch.changes.map { row -> row to Effect.DELETED.takeIf { row.isDeleted() } }, replaced = 0)

/** What a whole copy brought to a device that had none of it. */
internal fun itemsCopied(content: ChangeBatch): ExchangeItems =
    summarize(content.changes.filterNot { it.isDeleted() }.map { it to Effect.CREATED }, replaced = 0)
