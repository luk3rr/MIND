/*
 * Filename: McpPlanQueueTools.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanView
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The queue of the plan: its order, which subject is the current one and which are concluded. */
internal fun McpToolKit.planQueueTools(): List<McpTool> = listOf(
    planTool(
        "reorder_plan_subjects",
        "Give subjects of the queue a new order: they take, in the order given, the places the same subjects had, " +
            "and the others stay where they are. The current subject stays the current one. Answers the queue.",
        schemaOf(Arg("subjectUids", ARR, "The subjects, in the new order", true, LIST_OF_TEXT)),
        writes = true,
    ) { args -> decode<PlanSubjectOrder>(args) { queued(core.planning.reorderSubjects(it.subjectUids)) } },
    planTool(
        "set_current_plan_subject",
        "Make a subject of the queue the current one, without counting the one left as seen. Answers the queue.",
        schemaOf(Arg("subjectUid", STR, "The subject")),
        writes = true,
    ) { args -> decode<PlanSubjectRef>(args) { queued(core.planning.makeCurrent(it.subjectUid)) } },
    planTool(
        "advance_plan_queue",
        "Mark the current subject as seen now and make the next one the current. Answers the queue.",
        schemaOf(),
        writes = true,
    ) {
        when (val advanced = core.planning.advance()) {
            is Result.Fail -> advanced
            is Result.Ok -> Result.Ok(queueJson(advanced.data.plan))
        }
    },
    planTool(
        "complete_plan_subject",
        "Conclude a subject: it leaves the queue with everything it has. Answers the queue and the concluded ones.",
        schemaOf(Arg("subjectUid", STR, "The subject")),
        writes = true,
    ) { args -> decode<PlanSubjectRef>(args) { queued(core.planning.completeSubject(it.subjectUid)) } },
    planTool(
        "return_plan_subject",
        "Put a concluded subject back in its place of the queue. Answers the queue and the concluded ones.",
        schemaOf(Arg("subjectUid", STR, "The concluded subject")),
        writes = true,
    ) { args -> decode<PlanSubjectRef>(args) { queued(core.planning.returnSubject(it.subjectUid)) } },
)

private suspend fun queued(answer: Result<PlanView>): Result<JsonElement> = changed(answer) { plan ->
    Result.Ok(JsonObject(queueJson(plan) + ("concluded" to JsonArray(plan.concluded.map { refJson(it) }))))
}

internal suspend fun McpToolKit.listSubjects(input: PlanSubjectList): Result<JsonElement> = loaded { plan ->
    val listed = subjectsJson(plan)
    if (!input.includeArchived) return@loaded Result.Ok(listed)
    val archived = buildJsonObject {
        put("archived", JsonArray(plan.archived.subjects.map { archivedSubjectJson(plan, it) }))
    }
    Result.Ok(JsonObject(listed + archived))
}
