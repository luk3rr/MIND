/*
 * Filename: McpHistoryJson.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.planning.CardHistory
import com.luk3rr.mind.core.planning.LaneSpot
import com.luk3rr.mind.core.planning.LaneTime
import com.luk3rr.mind.core.planning.TaskEvent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What `truncated` and `nextOffset` may add to an answer. */
private const val PAGE_ROOM = 60

internal fun String?.json(): JsonElement = this?.let { JsonPrimitive(it) } ?: JsonNull

internal fun Long?.json(): JsonElement = this?.let { JsonPrimitive(it) } ?: JsonNull

internal fun summaryJson(card: CardHistory) = buildJsonObject {
    put("uid", card.uid)
    put("id", card.id.json())
    put("title", card.title)
    put("subject", card.subject)
    put("lane", card.lane)
    put("state", card.state?.name?.lowercase().json())
    put("archived", card.archived)
    put("createdAt", card.createdAt)
    put("historyComplete", card.fromStart)
    put("startedAt", card.startedAt.json())
    put("completedAt", card.completedAt.json())
    put("leadTimeSeconds", card.leadSeconds.json())
    put("timeInLanes", timesJson(card.times))
}

internal fun timesJson(times: List<LaneTime>) = JsonArray(
    times.map {
        buildJsonObject {
            put("lane", it.lane)
            put("state", it.state.name.lowercase())
            put("seconds", it.seconds)
            if (it.current) put("current", true)
        }
    },
)

/** The time of every card per column name and state, with how many cards spent it. */
internal fun totalsJson(times: List<LaneTime>) = JsonArray(
    times.groupBy { it.lane to it.state }.map { (key, entries) ->
        buildJsonObject {
            put("lane", key.first)
            put("state", key.second.name.lowercase())
            put("seconds", entries.sumOf { it.seconds })
            put("cards", entries.size)
        }
    },
)

private fun spotJson(spot: LaneSpot?): JsonElement = spot?.let {
    buildJsonObject {
        put("lane", it.lane)
        put("state", it.state.name.lowercase())
        put("subjectUid", it.subjectUid)
    }
} ?: JsonNull

internal fun eventJson(event: TaskEvent, card: CardHistory, named: Boolean) = buildJsonObject {
    put("at", event.at)
    if (named) {
        put("taskUid", event.taskUid)
        put("id", card.id.json())
        put("title", card.title)
        put("subject", card.subject)
    }
    put("kind", event.kind.name.lowercase())
    put("origin", event.origin.name.lowercase())
    event.client?.let { put("client", it) }
    event.from?.let { put("from", spotJson(it)) }
    event.to?.let { put("to", spotJson(it)) }
    if (event.fields.isNotEmpty()) {
        put("fields", JsonArray(event.fields.sorted().map { JsonPrimitive(it.name.lowercase()) }))
    }
    event.previousUid?.let { put("restoredFrom", it) }
}

/**
 * [head] with the page of [entries] under [name]: cut at [limit] and, by whole entries, at the size of an answer; then
 * `truncated` is true and `nextOffset` says where to go on.
 */
internal fun paged(head: JsonObject, name: String, entries: List<JsonObject>, limit: Int, offset: Int): JsonObject {
    val start = offset.coerceAtLeast(0)
    val base = JsonObject(
        head + mapOf("total" to JsonPrimitive(entries.size), "offset" to JsonPrimitive(start)),
    )
    var room = MAX_ANSWER_CHARS - PAGE_ROOM - name.length - base.toString().length
    val page = entries.drop(start).take(limit.coerceIn(1, MAX_LIMIT)).takeWhile {
        room -= it.toString().length + 1
        room >= 0
    }
    val next = start + page.size
    val more = if (next < entries.size) {
        mapOf("truncated" to JsonPrimitive(true), "nextOffset" to JsonPrimitive(next))
    } else {
        emptyMap()
    }
    return JsonObject(base + (name to JsonArray(page)) + more)
}
