/*
 * Filename: McpPlanActions.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.ArchivedTask
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.planning.TaskPlace
import com.luk3rr.mind.core.planning.TaskView
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal suspend fun McpToolKit.createTask(input: NewPlanTask): Result<JsonElement> = createTasks(
    NewPlanTasks(
        listOf(
            BatchItem(
                input.title,
                null,
                null,
                input.description,
                input.dueDate,
                input.markers,
                input.tags,
                input.parentUid,
            ),
        ),
        input.subject,
        input.subjectUid,
        input.lane,
        input.state,
        input.position,
        input.afterTaskUid,
        input.beforeTaskUid,
    ),
    single = true,
)

internal suspend fun McpToolKit.createTasks(input: NewPlanTasks, single: Boolean = false): Result<JsonElement> =
    withSubject(input.subjectUid, input.subject) { subject ->
        loaded { plan ->
            val place = when (val p = input.place()) {
                is Result.Fail -> return@loaded p
                is Result.Ok -> p.data ?: TaskPlace.End
            }
            val drafts = input.tasks.map { item ->
                val lane = when (val l = subject.laneNamed(item.lane ?: input.lane, item.state ?: input.state)) {
                    is Result.Fail -> return@loaded l
                    is Result.Ok -> l.data
                }
                val markers = when (val m = plan.markerUids(item.markers)) {
                    is Result.Fail -> return@loaded m
                    is Result.Ok -> m.data
                }
                TaskDraft(
                    subject.uid,
                    lane,
                    item.title,
                    markers,
                    item.description.orEmpty(),
                    item.tags,
                    item.dueDate.orEmpty(),
                    item.parentUid,
                )
            }
            when (val added = core.planning.addTasks(drafts, place)) {
                is Result.Fail -> added

                is Result.Ok -> {
                    val tasks = added.data.uids.mapNotNull { uid ->
                        added.data.plan.findTask(uid)?.let { added.data.plan.taskJson(it) }
                    }
                    Result.Ok(
                        if (single) {
                            buildJsonObject {
                                put("task", tasks.single())
                            }
                        } else {
                            buildJsonObject { put("tasks", JsonArray(tasks)) }
                        },
                    )
                }
            }
        }
    }

internal suspend fun McpToolKit.updateTask(input: PlanTaskChange): Result<JsonElement> = loaded { plan ->
    val task = plan.findTask(input.taskUid) ?: return@loaded noTask()
    val markers = when (val m = input.markers?.let { plan.markerUids(it) } ?: Result.Ok(task.markers)) {
        is Result.Fail -> return@loaded m
        is Result.Ok -> m.data
    }
    val draft = TaskDraft(
        task.subjectUid,
        task.laneUid,
        input.title ?: task.title,
        markers,
        input.description ?: task.description,
        input.tags ?: task.tags,
        input.dueDate ?: task.due?.date.orEmpty(),
        task.parent?.uid,
    )
    changed(core.planning.editTask(task.uid, draft)) { after ->
        after.findTask(task.uid)?.let { Result.Ok(buildJsonObject { put("task", after.taskJson(it)) }) } ?: noTask()
    }
}

internal suspend fun McpToolKit.reorder(input: PlanReorder): Result<JsonElement> = loaded { plan ->
    val first = input.taskUids.firstOrNull()?.let { plan.findTask(it) } ?: return@loaded noTask()
    val lane = input.laneUid ?: first.laneUid
    changed(core.planning.reorderTasks(lane, input.taskUids)) { after ->
        val subject = after.subject(first.subjectUid) ?: return@changed noSubject()
        val tasks = subject.lanes.firstOrNull { it.uid == lane }?.tasks.orEmpty()
        Result.Ok(buildJsonObject { put("tasks", JsonArray(tasks.map { after.taskJson(it) })) })
    }
}

internal suspend fun McpToolKit.complete(ref: PlanTaskRef): Result<JsonElement> = loaded { plan ->
    val task = plan.findTask(ref.taskUid) ?: return@loaded noTask()
    val done = plan.subject(task.subjectUid)?.lanes?.firstOrNull { it.state == LaneState.DONE }
        ?: return@loaded invalid("This subject has no done column; create one with create_plan_lane.")
    changed(core.planning.placeTask(task.uid, done.uid, TaskPlace.End)) { after ->
        after.findTask(task.uid)?.let { Result.Ok(buildJsonObject { put("task", after.taskJson(it)) }) } ?: noTask()
    }
}

/** The tasks the filters of [query] keep, in the order of the boards, or why a filter is not one. */
internal fun PlanView.matching(query: PlanTaskQuery): Result<List<TaskView>> {
    val wantedState = laneState(query.state)
    val marker = query.marker?.let { name -> markers.firstOrNull { it.title.equals(name.trim(), true) }?.uid }
    val problem = when {
        query.state != null && wantedState == null -> "state must be todo, doing or done."

        query.marker != null && marker == null ->
            "Unknown marker '${query.marker}'. Markers: ${markers.joinToString { it.title }}."

        else -> null
    }
    if (problem != null) return invalid(problem)
    return Result.Ok(
        subjectsNamed(query.subjectUid, query.subject).flatMap { subject ->
            subject.lanes.filter { lane -> query.keeps(lane, wantedState) }.flatMap { it.tasks }
        }.filter { query.keeps(it, marker) },
    )
}

internal fun tasksJson(plan: PlanView, query: PlanTaskQuery): Result<JsonElement> {
    val found = when (val matched = plan.matching(query)) {
        is Result.Fail -> return matched
        is Result.Ok -> matched.data
    }
    val offset = query.offset.coerceAtLeast(0)
    val limit = query.limit.coerceIn(1, MAX_LIMIT)
    return Result.Ok(
        buildJsonObject {
            put("total", found.size)
            put("offset", offset)
            put("tasks", JsonArray(found.drop(offset).take(limit).map { plan.taskJson(it) }))
            if (query.includeArchived) {
                val gone = plan.archived.tasks.filter { query.keepsArchived(it) }
                put("archivedTotal", gone.size)
                put("archived", JsonArray(gone.drop(offset).take(limit).map { archivedTaskJson(it) }))
            }
        },
    )
}

internal fun PlanView.subjectsNamed(uid: String?, title: String?): List<SubjectView> = when {
    uid != null -> listOfNotNull(subject(uid))
    title != null -> subjects.filter { it.title.equals(title.trim(), ignoreCase = true) }
    else -> subjects
}

/** The archived cards have no board to ask about: they are told apart by subject, column, tag and prefix. */
private fun PlanTaskQuery.keepsArchived(task: ArchivedTask): Boolean =
    (subjectUid == null || task.subjectUid == subjectUid) &&
        (subject == null || task.subject.equals(subject.trim(), true)) &&
        (lane == null || task.lane.equals(lane.trim(), true)) &&
        (tag == null || task.tags.any { it.equals(tag.trim().trimStart('#'), ignoreCase = true) }) &&
        (prefix == null || task.id?.substringBeforeLast('-').equals(prefix.trim(), ignoreCase = true)) &&
        (parentUid == null || task.parentUid == parentUid) &&
        (includeSubtasks || task.parentUid == null)

private fun PlanTaskQuery.keeps(lane: LaneView, wanted: LaneState?): Boolean =
    (wanted == null || lane.state == wanted) && (this.lane == null || lane.title.equals(this.lane.trim(), true))

private fun PlanTaskQuery.keeps(task: TaskView, marker: String?): Boolean {
    val day = task.due?.date
    return (includeSubtasks || task.parent == null) &&
        startsWithPrefix(task) &&
        isChildOfParent(task) &&
        (marker == null || marker in task.markers) &&
        (tag == null || task.tags.any { it.equals(tag.trim().trimStart('#'), ignoreCase = true) }) &&
        (dueFrom == null || (day != null && day >= dueFrom)) &&
        (dueTo == null || (day != null && day <= dueTo))
}
