/*
 * Filename: McpReadingTools.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.metrics.DocKey
import com.luk3rr.mind.core.metrics.Document
import com.luk3rr.mind.core.metrics.ReadingFacts
import com.luk3rr.mind.core.reading.PageRanges
import com.luk3rr.mind.core.time.wire
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

internal val SCOPE_ARGS = arrayOf(
    Arg("workspaceId", INT, "Only this workspace (and the books its plan cards cite)", false),
    Arg("materialId", INT, "Only this material of the workspace", false),
    Arg("bookUid", STR, "Only this book of the catalog", false),
    Arg("taskUid", STR, "Only what this plan card cites", false),
    Arg("id", STR, "The card by its id, such as PORT-3, instead of taskUid", false),
    Arg("subject", STR, "The subject of the card, by title", false),
    Arg("subjectUid", STR, "The subject of the card", false),
)

internal val DAY_ARGS = arrayOf(
    Arg("from", STR, "First study day, yyyy-mm-dd", false),
    Arg("to", STR, "Last study day, yyyy-mm-dd (default today)", false),
    Arg("days", INT, "The last N study days, today included, instead of from and to", false),
)

@Serializable
internal data class ReadingLogQuery(
    val from: String? = null,
    val to: String? = null,
    val days: Int? = null,
    val workspaceId: Int? = null,
    val materialId: Int? = null,
    val bookUid: String? = null,
    val taskUid: String? = null,
    val id: String? = null,
    val subject: String? = null,
    val subjectUid: String? = null,
    val includeArchived: Boolean = false,
    val limit: Int? = null,
    val offset: Int = 0,
) {
    val scope get() = ScopeArgs(workspaceId, materialId, bookUid, taskUid, id, subjectUid, subject)
}

private const val MINUTE = 60.0
private const val TENTHS = 10.0
private const val MAX_DAYS = 3660

/** Seconds as minutes with one decimal. */
internal fun minutes(seconds: Int): Double = kotlin.math.round(seconds / MINUTE * TENTHS) / TENTHS

/** The study days a call asks for; `null` for an end that is open. */
internal fun McpToolKit.dayRange(from: String?, to: String?, days: Int?): Result<Pair<String?, String?>> = when {
    days != null && (from != null || to != null) -> invalid("Give either days or from and to.")
    days != null && days !in 1..MAX_DAYS -> invalid("days: 1 to $MAX_DAYS.")
    listOfNotNull(from, to).any { !isDate(it) } -> invalid("from and to: write the date as yyyy-mm-dd.")
    from != null && to != null && from > to -> invalid("from: it is after to.")
    days != null -> Result.Ok(core.studyDay(days - 1) to core.studyDay(0))
    else -> Result.Ok(from to to)
}

internal fun JsonObjectBuilder.document(facts: ReadingFacts, doc: Document) {
    when (val key = doc.key) {
        is DocKey.Material -> {
            put("workspaceId", key.workspaceId)
            put("workspace", facts.workspaces.firstOrNull { it.id == key.workspaceId }?.name)
            put("materialId", key.materialId)
        }

        is DocKey.Book -> put("bookUid", key.uid)
    }
    put("title", doc.title)
    put("format", doc.format)
}

private val READING = TimeSource.READING.wire()

/** One document on one study day; [pages] is `null` when what was read of it that day is not known. */
private class DayReading(val day: String, val doc: Document, val read: PageRanges?, val seconds: Int) {
    fun pages(trackingSince: String?): Int? {
        // Before the first record the pages of a day are not known; a document without pages has none to count.
        val tracked = trackingSince != null && day >= trackingSince
        return if (tracked && (read != null || doc.pages != null)) read?.count ?: 0 else null
    }

    fun json(facts: ReadingFacts): JsonObject = buildJsonObject {
        put("day", day)
        document(facts, doc)
        put("pages", pages(facts.trackingSince))
        if (read != null) {
            put("firstPage", read.first)
            put("lastPage", read.last)
            if (!doc.paged) put("pagesApproximate", true)
        }
        put("seconds", seconds)
        put("minutes", minutes(seconds))
    }
}

/** The days of reading of every document, oldest first and by title within a day. */
private fun ReadingFacts.series(): List<DayReading> {
    val read = pages.associate { (it.day to it.doc) to it.pages }
    val seconds = mutableMapOf<Pair<String, DocKey>, Int>()
    for (slice in time) {
        val doc = slice.doc
        if (slice.source == READING && doc != null) seconds.merge(slice.day to doc, slice.seconds, Int::plus)
    }
    return (read.keys + seconds.keys).mapNotNull { key ->
        documents[key.second]?.let { DayReading(key.first, it, read[key], seconds[key] ?: 0) }
    }.sortedWith(compareBy({ it.day }, { it.doc.title }))
}

private suspend fun McpToolKit.readingLog(query: ReadingLogQuery): Result<JsonElement> {
    val range = when (val found = dayRange(query.from, query.to, query.days)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    val facts = when (val found = core.metrics.facts()) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    return documentFilter(query.scope, query.includeArchived, facts).map { wanted ->
        val (from, to) = range
        val series = facts.series().filter {
            (from == null || it.day >= from) && (to == null || it.day <= to) && wanted(it.doc.key)
        }
        val head = buildJsonObject {
            put("today", core.studyDay(0))
            put("from", from)
            put("to", to)
            put("pagesTrackedSince", facts.trackingSince)
            put("totalPages", series.sumOf { it.pages(facts.trackingSince) ?: 0 })
            put("totalSeconds", series.sumOf { it.seconds })
            unavailable(facts)
        }
        paged(head, "rows", series.map { it.json(facts) }, query.offset, query.limit)
    }
}

/** Says what could not be read, when something could not. */
internal fun JsonObjectBuilder.unavailable(facts: ReadingFacts) {
    if (facts.unavailable.isNotEmpty()) {
        putJsonArray("unavailable") { facts.unavailable.forEach { add(JsonPrimitive(it)) } }
    }
}

internal fun McpToolKit.readingTools(): List<McpTool> = listOf(
    McpTool(
        "reading_log",
        "The raw reading series: one row for each study day and material or book, with the pages read that day and " +
            "the reading time. Pages are recorded only from pagesTrackedSince on; before it pages is null. The study " +
            "day turns over at 4 a.m.",
        schemaOf(
            *DAY_ARGS,
            *SCOPE_ARGS,
            Arg("includeArchived", BOOL, "Also archived workspaces", false),
            Arg("limit", INT, "Most rows (default $DEFAULT_ROWS, up to $MAX_ROWS)", false),
            Arg("offset", INT, "Rows to skip", false),
        ),
        writes = false,
    ) { args -> decode<ReadingLogQuery>(args) { readingLog(it) } },
)
