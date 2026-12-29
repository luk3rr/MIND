/*
 * Filename: McpPlanMove.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.core.planning.TaskPlace
import com.luk3rr.mind.core.planning.TaskView
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal fun McpToolKit.planMoveTools(): List<McpTool> = listOf(
    planTool(
        "move_plan_task",
        "Move a task to another column (by name or state) and/or to another place in its column. Without a column " +
            "it stays in its own; moving to another column without a place puts it at the end. With subject or " +
            "subjectUid it goes to the board of another subject: same uid, new id (the old one still finds it), " +
            "subtasks go along, a subtask moved alone stops being one.",
        schemaOf(
            Arg("taskUid", STR, "The task"),
            Arg("subjectUid", STR, "Board to move it to (default: its own)", false),
            Arg("subject", STR, "Or that subject's title", false),
            Arg("lane", STR, "Column name", false),
            Arg("state", STR, "Column state todo, doing or done", false),
            *PLACE_ARGS,
        ),
        writes = true,
    ) { args -> decode<PlanTaskMove>(args) { moveTask(it) } },
)

internal suspend fun McpToolKit.moveTask(input: PlanTaskMove): Result<JsonElement> = loaded { plan ->
    val task = plan.findTask(input.taskUid) ?: return@loaded noTask()
    val from = plan.subject(task.subjectUid) ?: return@loaded noSubject()
    val to = when {
        input.subjectUid == null && input.subject == null -> from

        else -> plan.subjectsNamed(input.subjectUid, input.subject).singleOrNull()
            ?: return@loaded invalid("There is no single subject by that subjectUid or subject.")
    }
    if (to.uid != from.uid) return@loaded moveAcross(plan, task, to, input)
    moveWithin(task, from, input)
}

/** To another column of its own board, and/or to another place in its column. */
private suspend fun McpToolKit.moveWithin(task: TaskView, from: SubjectView, input: PlanTaskMove): Result<JsonElement> {
    val place = when (val found = input.place()) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    val named = input.lane != null || input.state != null
    if (!named && place == null) return invalid("Give a column (lane or state) and/or a place.")
    val lane = if (named) {
        when (val found = from.laneNamed(input.lane, input.state)) {
            is Result.Fail -> return found
            is Result.Ok -> found.data
        }
    } else {
        null
    }
    return changed(core.planning.placeTask(task.uid, lane, place ?: TaskPlace.End)) { after ->
        after.findTask(task.uid)?.let { Result.Ok(buildJsonObject { put("task", after.taskJson(it)) }) } ?: noTask()
    }
}

/** To a column of another subject: the one asked for, else the one with the state of the column it leaves. */
private suspend fun McpToolKit.moveAcross(
    plan: PlanView,
    task: TaskView,
    to: SubjectView,
    input: PlanTaskMove,
): Result<JsonElement> {
    val named = input.lane != null || input.state != null
    val state = plan.subject(task.subjectUid)?.lanes?.firstOrNull { it.uid == task.laneUid }?.state
    val asked = if (named) input.state else state?.takeIf { s -> to.lanes.any { it.state == s } }?.name?.lowercase()
    val lane = when (val found = to.laneNamed(input.lane, asked)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    val place = when (val found = input.place()) {
        is Result.Fail -> return found
        is Result.Ok -> found.data ?: TaskPlace.End
    }
    return changed(core.planning.moveTaskToBoard(task.uid, lane, place)) { after ->
        after.findTask(task.uid)?.let { moved ->
            Result.Ok(
                buildJsonObject {
                    put("task", after.taskJson(moved))
                    task.parent?.let { put("detachedFromParent", it.uid) }
                },
            )
        } ?: noTask()
    }
}
