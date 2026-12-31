/*
 * Filename: McpAnswerSize.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/** What 'truncated' and 'nextOffset' may add to an answer. */
private const val PAGING_ROOM = 60

private val TEXT_FIELDS = setOf("description", "links")

private val JsonElement.chars: Int get() = toString().length

private fun JsonElement.withoutText(): JsonObject = JsonObject((this as JsonObject).filterKeys { it !in TEXT_FIELDS })

private fun JsonElement.marked(): JsonObject = JsonObject(withoutText() + ("descriptionOmitted" to JsonPrimitive(true)))

/**
 * The answer of `list_plan_tasks`, without the descriptions when a summary was asked, and cut to whole entries so that
 * it is never larger than [MAX_ANSWER_CHARS]. An answer that fits is the same as without the limit.
 */
internal fun fitTaskList(args: JsonObject, answer: JsonElement): JsonElement {
    val summary = (args["summary"] as? JsonPrimitive)?.booleanOrNull == true
    val given = answer as JsonObject
    val lists = listOf("tasks", "archived").mapNotNull { name ->
        (given[name] as? JsonArray)?.let { entries ->
            name to if (summary && name == "tasks") entries.map { it.withoutText() } else entries.toList()
        }
    }
    val whole = JsonObject(given + lists.associate { (name, entries) -> name to JsonArray(entries) })
    if (whole.chars <= MAX_ANSWER_CHARS) return whole

    // The two lists share the offset, so both are cut after the same number of entries.
    var room = MAX_ANSWER_CHARS - PAGING_ROOM - JsonObject(given + lists.associate { it.first to JsonArray(listOf()) })
        .chars
    var kept = 0
    val longest = lists.maxOf { it.second.size }
    while (kept < longest) {
        val cost = lists.sumOf { (_, entries) -> entries.getOrNull(kept)?.let { it.chars + 1 } ?: 0 }
        if (cost > room) break
        room -= cost
        kept++
    }
    val pages = lists.associate { (name, entries) ->
        // An entry too large to fit alone goes without its text, so that paging always moves on.
        name to JsonArray(if (kept == 0) entries.take(1).map { it.marked() } else entries.take(kept))
    }
    val next = ((given["offset"] as? JsonPrimitive)?.intOrNull ?: 0) + maxOf(kept, 1)
    return JsonObject(
        given + pages + mapOf("truncated" to JsonPrimitive(true), "nextOffset" to JsonPrimitive(next)),
    )
}

/** The answer of `get_plan_task`: when it is too large, the subtasks go without their text. */
internal fun fitTask(answer: JsonElement): JsonElement {
    val task = answer as JsonObject
    if (task.chars <= MAX_ANSWER_CHARS) return task
    val subtasks = (task["subtasks"] as? JsonArray).orEmpty().map { it.marked() }
    val lighter = JsonObject(task + ("subtasks" to JsonArray(subtasks)))
    return if (lighter.chars <=
        MAX_ANSWER_CHARS
    ) {
        lighter
    } else {
        JsonObject(lighter.marked() + ("subtasks" to JsonArray(subtasks)))
    }
}
