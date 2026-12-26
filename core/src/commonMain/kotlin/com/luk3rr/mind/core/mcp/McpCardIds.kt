/*
 * Filename: McpCardIds.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.TaskView
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The arguments that name a task, alone or in a list. */
private val TASK_ARGS = setOf("taskUid", "parentUid", "afterTaskUid", "beforeTaskUid", "taskUids")

private val CARD_ID = Regex("[A-Za-z][A-Za-z0-9]{1,9}-[0-9]+")

/** The arguments of a call with every card identifier, such as `PORT-12`, replaced by the uid of the task. */
internal suspend fun McpToolKit.withUids(args: JsonObject): JsonObject {
    if (!args.namesCards()) return args
    val plan = (core.planning.load() as? Result.Ok)?.data ?: return args
    return plan.resolved(args) as JsonObject
}

/** The uid of the task an identifier names: its own, then one it had on another board, then an archived one. */
internal fun PlanView.uidOf(cardId: String): String? {
    val wanted = cardId.uppercase()
    val tasks = subjects.flatMap { it.tasks }
    return tasks.firstOrNull { it.id == wanted }?.uid
        ?: tasks.firstOrNull { wanted in it.formerIds }?.uid
        ?: archivedIds[wanted]
}

private fun JsonElement.namesCards(): Boolean = when (this) {
    is JsonObject -> any { (key, value) -> if (key in TASK_ARGS) value.hasCardId() else value.namesCards() }
    is JsonArray -> any { it.namesCards() }
    else -> false
}

private fun JsonElement.hasCardId(): Boolean = when (this) {
    is JsonPrimitive -> isString && CARD_ID.matches(content)
    is JsonArray -> any { it.hasCardId() }
    else -> false
}

private fun PlanView.resolved(element: JsonElement, namesTask: Boolean = false): JsonElement = when (element) {
    is JsonObject -> JsonObject(element.mapValues { (key, value) -> resolved(value, key in TASK_ARGS) })

    is JsonArray -> JsonArray(element.map { resolved(it, namesTask) })

    is JsonPrimitive -> element.takeUnless { namesTask && it.hasCardId() }
        ?: uidOf(element.content)?.let(::JsonPrimitive) ?: element
}

internal fun PlanTaskQuery.startsWithPrefix(task: TaskView): Boolean =
    prefix == null || task.id?.substringBeforeLast('-').equals(prefix.trim(), ignoreCase = true)

internal fun PlanTaskQuery.isChildOfParent(task: TaskView): Boolean = parentUid == null || task.parent?.uid == parentUid
