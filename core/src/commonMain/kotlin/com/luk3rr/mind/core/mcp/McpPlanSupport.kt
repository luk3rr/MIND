/*
 * Filename: McpPlanSupport.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal inline fun <reified T> McpToolKit.decode(
    args: JsonObject,
    use: (T) -> Result<JsonElement>,
): Result<JsonElement> = when (val input = decodeInput<T>(args)) {
    is Result.Fail -> input
    is Result.Ok -> use(input.data)
}

/** Runs [use] on the planning as it is now. */
internal suspend fun McpToolKit.loaded(use: suspend (PlanView) -> Result<JsonElement>): Result<JsonElement> =
    when (val plan = core.planning.load()) {
        is Result.Fail -> plan
        is Result.Ok -> use(plan.data)
    }

/** Runs [use] on the planning after a change, or answers why the change was refused. */
internal suspend fun changed(
    answer: Result<PlanView>,
    use: suspend (PlanView) -> Result<JsonElement>,
): Result<JsonElement> = when (answer) {
    is Result.Fail -> answer
    is Result.Ok -> use(answer.data)
}

internal fun noTask(): Result.Fail = fail(ErrorCode.VALIDATION_ERROR, "There is no such task (it may be archived).")

internal fun noSubject(): Result.Fail = fail(ErrorCode.VALIDATION_ERROR, "There is no such subject.")

internal fun invalid(message: String): Result.Fail = fail(ErrorCode.VALIDATION_ERROR, message)

/** The subject a call names by uid or by title; the titles are compared in small letters. */
internal suspend fun McpToolKit.withSubject(
    uid: String?,
    title: String?,
    use: suspend (SubjectView) -> Result<JsonElement>,
): Result<JsonElement> = loaded { plan ->
    val found = when {
        uid != null -> plan.subject(uid)

        title != null -> plan.subjects.filter { it.title.equals(title.trim(), ignoreCase = true) }
            .let { matches ->
                if (matches.size >
                    1
                ) {
                    return@loaded invalid("More than one subject is called '$title'; use subjectUid.")
                } else {
                    matches.firstOrNull()
                }
            }

        else -> return@loaded invalid("Say the subject with subjectUid or subject.")
    }
    if (found == null) noSubject() else use(found)
}

internal suspend fun McpToolKit.linkWorkspace(input: PlanSubjectWorkspace): Result<JsonElement> {
    val id = input.workspaceId
    val problem = id?.let { notInUse(it) }
    return problem ?: changed(core.planning.linkWorkspace(input.subjectUid, id)) { plan ->
        plan.subject(input.subjectUid)?.let { subject ->
            // A dry run links a workspace without an identity by a stand-in, which the view cannot lead back to it.
            val shown = id?.let { JsonPrimitive(it) } ?: JsonNull
            Result.Ok(JsonObject(subjectJson(plan, subject) + ("workspaceId" to shown)))
        } ?: noSubject()
    }
}

/** Why the plan cannot be linked to the workspace [id], or `null` when it can. */
private suspend fun McpToolKit.notInUse(id: Int): Result.Fail? = when (val list = workspaces()) {
    is Result.Fail -> list

    is Result.Ok -> invalid("workspaceId: there is no workspace $id in use (archived ones cannot be linked).")
        .takeIf { list.data.workspaces.none { it.id == id } }
}
