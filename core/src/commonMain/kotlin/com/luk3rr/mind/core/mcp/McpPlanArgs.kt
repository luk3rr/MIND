/*
 * Filename: McpPlanArgs.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.core.planning.TaskPlace
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal val LIST_OF_TEXT = buildJsonObject { put("items", buildJsonObject { put("type", STR) }) }
internal val LIST_OF_OBJECTS = buildJsonObject { put("items", buildJsonObject { put("type", OBJ) }) }

internal const val PLACE_ABOUT = "Where in the column: 'start' or 'end' (default end)"
internal const val DEFAULT_LIMIT = 100
internal const val MAX_LIMIT = 300

/** How the place of a task is said: one of [position], [afterTaskUid] and [beforeTaskUid]. */
internal interface PlaceArgs {
    val position: String?
    val afterTaskUid: String?
    val beforeTaskUid: String?
}

@Serializable
internal data class NewPlanTask(
    val title: String,
    val subject: String? = null,
    val subjectUid: String? = null,
    val lane: String? = null,
    val state: String? = null,
    val description: String? = null,
    val dueDate: String? = null,
    val markers: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val parentUid: String? = null,
    override val position: String? = null,
    override val afterTaskUid: String? = null,
    override val beforeTaskUid: String? = null,
) : PlaceArgs

@Serializable
internal data class BatchItem(
    val title: String,
    val lane: String? = null,
    val state: String? = null,
    val description: String? = null,
    val dueDate: String? = null,
    val markers: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val parentUid: String? = null,
)

@Serializable
internal data class NewPlanTasks(
    val tasks: List<BatchItem>,
    val subject: String? = null,
    val subjectUid: String? = null,
    val lane: String? = null,
    val state: String? = null,
    override val position: String? = null,
    override val afterTaskUid: String? = null,
    override val beforeTaskUid: String? = null,
) : PlaceArgs

@Serializable
internal data class PlanTaskChange(
    val taskUid: String,
    val title: String? = null,
    val description: String? = null,
    val dueDate: String? = null,
    val markers: List<String>? = null,
    val tags: List<String>? = null,
)

@Serializable
internal data class PlanTaskMove(
    val taskUid: String,
    val subject: String? = null,
    val subjectUid: String? = null,
    val lane: String? = null,
    val state: String? = null,
    override val position: String? = null,
    override val afterTaskUid: String? = null,
    override val beforeTaskUid: String? = null,
) : PlaceArgs

@Serializable
internal data class PlanReorder(val taskUids: List<String>, val laneUid: String? = null)

@Serializable
internal data class PlanTaskRef(val taskUid: String)

@Serializable
internal data class PlanSubjectRef(val subjectUid: String)

@Serializable
internal data class PlanSubjectPrefix(val subjectUid: String, val prefix: String)

@Serializable
internal data class PlanSubjectRename(val subjectUid: String, val title: String)

@Serializable
internal data class PlanLaneNew(
    val title: String,
    val state: String,
    val subject: String? = null,
    val subjectUid: String? = null,
)

@Serializable
internal data class PlanTaskQuery(
    val subject: String? = null,
    val subjectUid: String? = null,
    val lane: String? = null,
    val state: String? = null,
    val prefix: String? = null,
    val marker: String? = null,
    val tag: String? = null,
    val dueFrom: String? = null,
    val dueTo: String? = null,
    val includeSubtasks: Boolean = true,
    val parentUid: String? = null,
    val limit: Int = DEFAULT_LIMIT,
    val offset: Int = 0,
    val includeArchived: Boolean = false,
    val summary: Boolean = false,
)

@Serializable
internal data class PlanTaskFind(
    val taskUid: String? = null,
    val id: String? = null,
    val subject: String? = null,
    val subjectUid: String? = null,
)

internal val SUBJECT_ARGS = arrayOf(
    Arg("subjectUid", STR, "The subject (see list_plan_subjects)", false),
    Arg("subject", STR, "Or the title of the subject, when you do not have its uid", false),
)

internal val PLACE_ARGS = arrayOf(
    Arg("position", STR, PLACE_ABOUT, false),
    Arg("afterTaskUid", STR, "Put it right after this task of the column", false),
    Arg("beforeTaskUid", STR, "Put it right before this task of the column", false),
)

internal val TASK_FIELDS = arrayOf(
    Arg("description", STR, "Markdown, several lines allowed", false),
    Arg("dueDate", STR, "yyyy-mm-dd", false),
    Arg("markers", ARR, "Marker names, such as Teoria or Questões (see list_plan_subjects)", false, LIST_OF_TEXT),
    Arg("tags", ARR, "Tags", false, LIST_OF_TEXT),
)

internal fun laneState(text: String?): LaneState? = when (text?.lowercase()) {
    "todo" -> LaneState.TODO
    "doing" -> LaneState.DOING
    "done" -> LaneState.DONE
    else -> null
}

internal fun SubjectView.laneNamed(name: String?, state: String?): Result<String> {
    val wanted = laneState(state)
    if (state != null && wanted == null) return invalid("state must be todo, doing or done.")
    val lane = when {
        name != null -> lanes.firstOrNull { it.title.equals(name.trim(), ignoreCase = true) }
        wanted != null -> lanes.firstOrNull { it.state == wanted }
        else -> lanes.firstOrNull { it.state == LaneState.TODO } ?: lanes.firstOrNull()
    } ?: return invalid("There is no such column in '$title'. Columns: ${lanes.joinToString { it.title }}.")
    return Result.Ok(lane.uid)
}

internal fun PlaceArgs.place(): Result<TaskPlace?> {
    val given = listOf(position != null, afterTaskUid != null, beforeTaskUid != null).count { it }
    if (given > 1) return invalid("Give only one of position, afterTaskUid and beforeTaskUid.")
    return Result.Ok(
        when {
            afterTaskUid != null -> TaskPlace.After(afterTaskUid!!)
            beforeTaskUid != null -> TaskPlace.Before(beforeTaskUid!!)
            position == null -> null
            position.equals("start", true) -> TaskPlace.Start
            position.equals("end", true) -> TaskPlace.End
            else -> return invalid("position must be 'start' or 'end'.")
        },
    )
}

internal fun PlanView.markerUids(names: List<String>): Result<Set<String>> {
    val uids = names.map { name ->
        markers.firstOrNull { it.title.equals(name.trim(), ignoreCase = true) }?.uid
            ?: return invalid("Unknown marker '$name'. Markers: ${markers.joinToString { it.title }}.")
    }
    return Result.Ok(uids.toSet())
}

@Serializable
internal data class PlanSubjectWorkspace(val subjectUid: String, val workspaceId: Int?)

@Serializable
internal data class PlanSubjectList(val includeArchived: Boolean = false)

@Serializable
internal data class PlanSubjectOrder(val subjectUids: List<String>)
