/*
 * Filename: McpLaneTools.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanView
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
internal data class PlanLaneRename(val laneUid: String, val title: String)

@Serializable
internal data class PlanLaneArchive(val laneUid: String, val destinationLaneUid: String? = null)

@Serializable
internal data class PlanLaneOrder(val laneUids: List<String>)

private fun PlanView.subjectOfLane(laneUid: String) =
    subjects.firstOrNull { subject -> subject.lanes.any { it.uid == laneUid } }

/** The subject whose board has [laneUid] before [change], as it is after it. */
private suspend fun McpToolKit.onBoard(laneUid: String?, change: suspend () -> Result<PlanView>): Result<JsonElement> =
    loaded { plan ->
        val subject = laneUid?.let(plan::subjectOfLane) ?: return@loaded invalid("There is no such column.")
        changed(change()) { after ->
            after.subject(subject.uid)?.let { Result.Ok(subjectJson(after, it)) } ?: noSubject()
        }
    }

internal fun McpToolKit.planColumnTools(): List<McpTool> = listOf(
    planTool(
        "rename_plan_lane",
        "Rename a column of a board. Answers the subject with its columns.",
        schemaOf(Arg("laneUid", STR, "The column (see list_plan_subjects)"), Arg("title", STR, "Its new name")),
        writes = true,
    ) { args ->
        decode<PlanLaneRename>(args) { onBoard(it.laneUid) { core.planning.renameLane(it.laneUid, it.title) } }
    },
    planTool(
        "archive_plan_lane",
        "Take a column away from a board; its cards go to destinationLaneUid (required when it has cards). The " +
            "last column stays. It cannot be restored. Answers the subject.",
        schemaOf(
            Arg("laneUid", STR, "The column"),
            Arg("destinationLaneUid", STR, "Where its cards go", false),
        ),
        writes = true,
    ) { args ->
        decode<PlanLaneArchive>(args) {
            onBoard(it.laneUid) { core.planning.deleteLane(it.laneUid, it.destinationLaneUid) }
        }
    },
    planTool(
        "reorder_plan_lanes",
        "Give columns of one board a new order: they take, in the order given, the places the same columns had.",
        schemaOf(Arg("laneUids", ARR, "The columns, in the new order", true, LIST_OF_TEXT)),
        writes = true,
    ) { args ->
        decode<PlanLaneOrder>(args) { onBoard(it.laneUids.firstOrNull()) { core.planning.reorderLanes(it.laneUids) } }
    },
)
