/*
 * Filename: McpMetricsAnswer.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal const val DEFAULT_ROWS = 500
internal const val MAX_ROWS = 2000

/** What 'truncated' and 'nextOffset' may add to an answer. */
private const val PAGING_ROOM = 60

/**
 * [head] with one page of [rows] under [key]: from [offset], at most [limit], and only whole rows that fit the largest
 * answer. When rows are left, the answer says `truncated` and the `nextOffset` to ask for.
 */
internal fun paged(head: JsonObject, key: String, rows: List<JsonObject>, offset: Int, limit: Int?): JsonObject {
    val from = offset.coerceAtLeast(0)
    val wanted = rows.drop(from).take((limit ?: DEFAULT_ROWS).coerceIn(1, MAX_ROWS))
    var room = MAX_ANSWER_CHARS - PAGING_ROOM - JsonObject(head + (key to JsonArray(emptyList()))).toString().length
    val kept = wanted.takeWhile { row ->
        room -= row.toString().length + 1
        room >= 0
    }.ifEmpty { wanted.take(1) }
    val next = from + kept.size
    val more = if (next < rows.size) {
        mapOf("truncated" to JsonPrimitive(true), "nextOffset" to JsonPrimitive(next))
    } else {
        emptyMap()
    }
    return JsonObject(head + (key to JsonArray(kept)) + ("total" to JsonPrimitive(rows.size)) + more)
}
