/*
 * Filename: McpPlanJson.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.planning.ArchivedSubject
import com.luk3rr.mind.core.planning.ArchivedTask
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.core.planning.TaskView
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal fun PlanView.findTask(uid: String): TaskView? = subjects.firstNotNullOfOrNull { s ->
    s.tasks.firstOrNull {
        it.uid ==
            uid
    }
}

internal fun PlanView.subtasksOf(task: TaskView): List<TaskView> =
    subject(task.subjectUid)?.tasks.orEmpty().filter { it.parent?.uid == task.uid }

internal fun queueJson(plan: PlanView): JsonObject = buildJsonObject {
    put("today", plan.today)
    put(
        "subjects",
        JsonArray(
            plan.queue.mapIndexed { index, subject ->
                buildJsonObject {
                    put("order", index + 1)
                    put("uid", subject.uid)
                    put("title", subject.title)
                    put("current", subject.current)
                    put("daysSinceSeen", subject.daysSinceSeen?.let { JsonPrimitive(it) } ?: JsonNull)
                }
            },
        ),
    )
    put("current", plan.current?.let { refJson(it) } ?: JsonNull)
    put("next", plan.next?.let { refJson(it) } ?: JsonNull)
}

internal fun refJson(subject: SubjectView): JsonObject = buildJsonObject {
    put("uid", subject.uid)
    put("title", subject.title)
}

internal fun subjectsJson(plan: PlanView): JsonObject = buildJsonObject {
    put("subjects", JsonArray(plan.subjects.map { subjectJson(plan, it) }))
    put("markers", JsonArray(plan.markers.map { JsonPrimitive(it.title) }))
}

internal fun subjectJson(plan: PlanView, subject: SubjectView): JsonObject = buildJsonObject {
    put("uid", subject.uid)
    put("title", subject.title)
    put("prefix", subject.prefix?.let { JsonPrimitive(it) } ?: JsonNull)
    put("current", subject.current)
    put("concluded", plan.concluded.any { it.uid == subject.uid })
    put("workspaceId", subject.workspace?.id?.let { JsonPrimitive(it) } ?: JsonNull)
    put(
        "lanes",
        JsonArray(
            subject.lanes.map { lane ->
                buildJsonObject {
                    put("uid", lane.uid)
                    put("name", lane.title)
                    put("state", lane.state.name.lowercase())
                    put("taskCount", lane.tasks.size)
                }
            },
        ),
    )
}

internal fun archivedSubjectJson(plan: PlanView, subject: ArchivedSubject): JsonObject = buildJsonObject {
    put("uid", subject.uid)
    put("title", subject.title)
    put("prefix", subject.prefix?.let { JsonPrimitive(it) } ?: JsonNull)
    put("taskCount", plan.archived.tasks.count { it.subjectUid == subject.uid })
    put("archivedAt", subject.archivedAt?.let { JsonPrimitive(it) } ?: JsonNull)
}

internal fun archivedTaskJson(task: ArchivedTask): JsonObject = buildJsonObject {
    put("uid", task.uid)
    put("id", task.id?.let { JsonPrimitive(it) } ?: JsonNull)
    put("title", task.title)
    put("subjectUid", task.subjectUid)
    put("subject", task.subject)
    put("lane", task.lane)
    put("tags", JsonArray(task.tags.map { JsonPrimitive(it) }))
    put("parentUid", task.parentUid?.let { JsonPrimitive(it) } ?: JsonNull)
    put("archivedAt", task.archivedAt?.let { JsonPrimitive(it) } ?: JsonNull)
}

/** A task as the client reads it; the position counts from 1 in its column. */
internal fun PlanView.taskJson(task: TaskView): JsonObject {
    val subject = subject(task.subjectUid)
    val lane = subject?.lanes?.firstOrNull { it.uid == task.laneUid }
    return buildJsonObject {
        put("uid", task.uid)
        put("id", task.id?.let { JsonPrimitive(it) } ?: JsonNull)
        put("title", task.title)
        put("description", task.description)
        put("subjectUid", task.subjectUid)
        put("subject", subject?.title.orEmpty())
        put("laneUid", task.laneUid)
        put("lane", lane?.title.orEmpty())
        put("state", lane?.state?.name?.lowercase().orEmpty())
        put("position", (lane?.tasks?.indexOfFirst { it.uid == task.uid } ?: -1) + 1)
        put("markers", JsonArray(markers.filter { it.uid in task.markers }.map { JsonPrimitive(it.title) }))
        put("tags", JsonArray(task.tags.map { JsonPrimitive(it) }))
        put("dueDate", task.due?.date?.let { JsonPrimitive(it) } ?: JsonNull)
        put("overdue", task.due?.overdue ?: false)
        put("parentUid", task.parent?.uid?.let { JsonPrimitive(it) } ?: JsonNull)
        put("subtasks", task.children)
        put("subtasksDone", task.childrenDone)
    }
}
