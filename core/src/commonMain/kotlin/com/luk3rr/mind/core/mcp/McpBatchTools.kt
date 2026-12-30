/*
 * Filename: McpBatchTools.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.listing.sortedByName
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.TaskLabels
import com.luk3rr.mind.core.planning.TaskView
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val MAX_BATCH = 200

@Serializable
internal data class PlanTasksLabels(
    val taskUids: List<String>? = null,
    val filter: PlanTaskQuery? = null,
    val tags: List<String>? = null,
    val addTags: List<String> = emptyList(),
    val removeTags: List<String> = emptyList(),
    val markers: List<String>? = null,
    val addMarkers: List<String> = emptyList(),
    val removeMarkers: List<String> = emptyList(),
) {
    val changesMarkers get() = markers != null || addMarkers.isNotEmpty() || removeMarkers.isNotEmpty()
    val changesTags get() = tags != null || addTags.isNotEmpty() || removeTags.isNotEmpty()
}

@Serializable
internal data class PlanTasksPick(val taskUids: List<String>? = null, val filter: PlanTaskQuery? = null)

@Serializable
internal data class PlanTagRename(val from: String, val to: String)

/** A tag as it is stored: no '#', in capitals. */
private fun tagName(raw: String) = raw.trim().trimStart('#').trim().uppercase()

/** Whether a filter narrows anything: a batch never takes the whole plan by an empty one. */
private val PlanTaskQuery.narrows: Boolean
    get() = listOf(subject, subjectUid, lane, state, prefix, marker, tag, dueFrom, dueTo, parentUid).any { it != null }

/** The tasks a batch is about: those listed, or those the filter keeps. */
private fun PlanView.picked(uids: List<String>?, filter: PlanTaskQuery?): Result<List<TaskView>> {
    if ((uids == null) == (filter == null)) return invalid("Give taskUids or filter, one of the two.")
    if (filter != null && !filter.narrows) return invalid("filter: give at least one filter.")
    val tasks = if (filter != null) {
        when (val matched = matching(filter)) {
            is Result.Fail -> return matched
            is Result.Ok -> matched.data
        }
    } else {
        uids.orEmpty().distinct().map { findTask(it) ?: return invalid("taskUids: there is no task $it.") }
    }
    return if (tasks.size > MAX_BATCH) {
        invalid("${tasks.size} tasks; at most $MAX_BATCH per call.")
    } else {
        Result.Ok(tasks)
    }
}

/** The labels each of the [tasks] ends with. */
private fun PlanView.labels(tasks: List<TaskView>, input: PlanTasksLabels): Result<List<TaskLabels>> {
    val found = listOf(input.markers.orEmpty(), input.addMarkers, input.removeMarkers).map { markerUids(it) }
    found.firstNotNullOfOrNull { it as? Result.Fail }?.let { return it }
    val (whole, added, removed) = found.map { (it as Result.Ok).data }
    val gone = (input.removeTags + input.addTags).map(::tagName).toSet()
    return Result.Ok(
        tasks.map { task ->
            val kept = input.tags ?: task.tags.filter { tagName(it) !in gone }
            val markers = if (input.markers != null) whole else task.markers
            TaskLabels(
                task.uid,
                (kept + input.addTags).distinctBy(::tagName).takeIf { input.changesTags },
                (markers - removed + added).takeIf { input.changesMarkers },
            )
        },
    )
}

private fun McpToolKit.tasksAnswer(plan: PlanView, uids: List<String>): Result<JsonElement> = Result.Ok(
    buildJsonObject {
        put("changed", uids.size)
        put("tasks", JsonArray(uids.mapNotNull { uid -> plan.findTask(uid)?.let { plan.taskJson(it) } }))
    },
)

private suspend fun McpToolKit.labelTasks(input: PlanTasksLabels): Result<JsonElement> = loaded { plan ->
    if (!input.changesTags && !input.changesMarkers) return@loaded invalid("Give tags or markers to change.")
    val tasks = when (val found = plan.picked(input.taskUids, input.filter)) {
        is Result.Fail -> return@loaded found
        is Result.Ok -> found.data
    }
    val changes = when (val found = plan.labels(tasks, input)) {
        is Result.Fail -> return@loaded found
        is Result.Ok -> found.data
    }
    changed(core.planning.labelTasks(changes)) { after -> tasksAnswer(after, tasks.map { it.uid }) }
}

private suspend fun McpToolKit.archiveTasks(input: PlanTasksPick): Result<JsonElement> = loaded { plan ->
    val tasks = when (val found = plan.picked(input.taskUids, input.filter)) {
        is Result.Fail -> return@loaded found
        is Result.Ok -> found.data
    }
    val uids = tasks.flatMap { task -> listOf(task.uid) + plan.subtasksOf(task).map { it.uid } }.distinct()
    changed(core.planning.archiveTasks(tasks.map { it.uid })) {
        Result.Ok(buildJsonObject { put("archivedTaskUids", JsonArray(uids.map(::JsonPrimitive))) })
    }
}

/** The tags in use on the boards, with how many cards have each. */
private fun tagsJson(plan: PlanView): JsonElement = buildJsonObject {
    val counts = plan.subjects.flatMap { it.tasks }.flatMap { it.tags }.map(::tagName).groupingBy { it }.eachCount()
    put(
        "tags",
        JsonArray(
            counts.entries.sortedByName { it.key }.map { (tag, count) ->
                buildJsonObject {
                    put("tag", tag)
                    put("count", count)
                }
            },
        ),
    )
}

private suspend fun McpToolKit.renameTag(input: PlanTagRename): Result<JsonElement> = loaded { plan ->
    val from = tagName(input.from)
    val to = tagName(input.to)
    if (from.isEmpty() || to.isEmpty()) return@loaded invalid("from and to must name a tag.")
    val tasks = plan.subjects.flatMap { it.tasks }.filter { task -> task.tags.any { tagName(it) == from } }
    if (tasks.isEmpty()) return@loaded invalid("from: no card has the tag $from.")
    val changes = tasks.map { task ->
        TaskLabels(task.uid, task.tags.map { if (tagName(it) == from) to else it }.distinctBy(::tagName))
    }
    changed(core.planning.labelTasks(changes)) { after -> tasksAnswer(after, tasks.map { it.uid }) }
}

private val PICK_ARGS = arrayOf(
    Arg("taskUids", ARR, "The cards (uid or id); or use filter", false, LIST_OF_TEXT),
    Arg("filter", OBJ, "The filters of list_plan_tasks, such as {\"subject\":\"Português\",\"state\":\"done\"}", false),
)

internal fun McpToolKit.planBatchTools(): List<McpTool> = listOf(
    planTool(
        "update_plan_tasks",
        "Change the tags and markers of several cards at once, all or none (up to 200). 'tags' and 'markers' replace " +
            "the whole list; add*/remove* change it. Tags are kept in capitals.",
        schemaOf(
            *PICK_ARGS,
            Arg("tags", ARR, "The whole new list of tags", false, LIST_OF_TEXT),
            Arg("addTags", ARR, "Tags to add", false, LIST_OF_TEXT),
            Arg("removeTags", ARR, "Tags to take away", false, LIST_OF_TEXT),
            Arg("markers", ARR, "The whole new list of markers", false, LIST_OF_TEXT),
            Arg("addMarkers", ARR, "Markers to check", false, LIST_OF_TEXT),
            Arg("removeMarkers", ARR, "Markers to uncheck", false, LIST_OF_TEXT),
        ),
        writes = true,
    ) { args -> decode<PlanTasksLabels>(args) { labelTasks(it) } },
    planTool(
        "archive_plan_tasks",
        "Archive several cards and their subtasks at once, all or none (up to 200).",
        schemaOf(*PICK_ARGS),
        writes = true,
    ) { args -> decode<PlanTasksPick>(args) { archiveTasks(it) } },
    planTool(
        "rename_plan_tag",
        "Rename a tag on every card of the plan; a card that already has the new one keeps one of it.",
        schemaOf(Arg("from", STR, "The tag as it is"), Arg("to", STR, "Its new name")),
        writes = true,
    ) { args -> decode<PlanTagRename>(args) { renameTag(it) } },
)

internal fun McpToolKit.planTagReadTools(): List<McpTool> = listOf(
    planTool(
        "list_plan_tags",
        "The tags of the cards of the plan, each with how many cards have it (archived cards do not count).",
        schemaOf(),
        writes = false,
    ) { loaded { plan -> Result.Ok(tagsJson(plan)) } },
)
