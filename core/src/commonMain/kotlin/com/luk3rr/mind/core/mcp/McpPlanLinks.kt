/*
 * Filename: McpPlanLinks.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.mentions.Mention
import com.luk3rr.mind.core.mentions.MentionIndex
import com.luk3rr.mind.core.mentions.MentionKind
import com.luk3rr.mind.core.mentions.MentionRef
import com.luk3rr.mind.core.mentions.MentionSyntax
import com.luk3rr.mind.core.mentions.MentionTarget
import com.luk3rr.mind.core.planning.PlanningDryRun
import com.luk3rr.mind.core.planning.TaskDraft
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val MATERIAL_BY_NUMBER = "material:"
private const val DEFAULT_TARGETS = 30
private const val MAX_TARGETS = 100
private const val PAGE_FROM_ONE = "'page' starts at 1."

@Serializable
internal data class LinkSearch(
    val query: String = "",
    val type: String? = null,
    val workspaceId: Int? = null,
    val limit: Int? = null,
    val page: Int? = null,
)

@Serializable
internal data class LinksAdded(val taskUid: String, val links: List<String>, val page: Int? = null)

/**
 * A target as the client reads it: [ref] is what `add_plan_task_links` takes. A page asked for is in `page` and in the
 * markdown of the targets that have that page.
 */
private fun targetJson(target: MentionTarget, asked: Int?): JsonObject = buildJsonObject {
    val page = asked?.takeIf { target.pageFor(it) == it }
    target.pages?.let { put("pages", it) }
    page?.let { put("page", it) }
    put("type", target.kind.wire)
    put("name", target.name)
    put("where", target.where)
    val ref = target.ref
    put("ref", ref?.let { MentionSyntax.uri(it) } ?: "$MATERIAL_BY_NUMBER${target.workspaceId}:${target.materialId}")
    ref?.let { put("markdown", MentionSyntax.markdown(Mention(it, target.name, page))) }
    target.workspaceId?.let { put("workspaceId", it) }
    target.materialId?.let { put("materialId", it) }
}

internal suspend fun McpToolKit.searchLinkTargets(input: LinkSearch): Result<JsonElement> {
    val kind = input.type?.let { type ->
        MentionKind.entries.firstOrNull { it.wire == type.lowercase() }
            ?: return invalid("Unknown type '$type'. Types: ${MentionKind.entries.joinToString { it.wire }}.")
    }
    if (input.page != null && input.page < 1) return invalid(PAGE_FROM_ONE)
    return core.mentions.index().map { index ->
        val kinds = kind?.let { setOf(it) } ?: MentionKind.entries.toSet()
        val limit = (input.limit ?: DEFAULT_TARGETS).coerceIn(1, MAX_TARGETS)
        val found = index.search(input.query, input.workspaceId, kinds, limit)
        buildJsonObject { put("targets", JsonArray(found.map { targetJson(it, input.page) })) }
    }
}

private fun MentionIndex.targetOf(ref: String): MentionTarget? {
    if (!ref.startsWith(MATERIAL_BY_NUMBER)) return MentionSyntax.parseUri(ref)?.let { resolve(it).target }
    val numbers = ref.removePrefix(MATERIAL_BY_NUMBER).split(':').mapNotNull { it.toIntOrNull() }
    if (numbers.size != 2) return null
    return targets.firstOrNull {
        it.kind == MentionKind.MATERIAL && it.workspaceId == numbers[0] && it.materialId == numbers[1]
    }
}

private suspend fun McpToolKit.mentionOf(target: MentionTarget): Result<Mention> {
    // A dry run must not write, and linking a material may give its workspace an identity.
    if (target.ref == null && currentCoroutineContext()[PlanningDryRun] != null) {
        return Result.Ok(Mention(MentionRef(target.kind, target.uid, "dry-run"), target.name))
    }
    return core.mentions.link(target)
}

/** Why [page] cannot be cited on [target], or `null` when it can or none was asked. */
private fun pageProblem(target: MentionTarget, page: Int?): String? = when {
    page == null -> null
    page < 1 -> PAGE_FROM_ONE
    !target.paged -> "'${target.name}' has no pages: only books with a PDF and PDF materials do."
    target.pageFor(page) != page -> "'${target.name}' has ${target.pages} pages."
    else -> null
}

/** Why the links asked for cannot be taken as they are, or `null`. */
private fun requestProblem(input: LinksAdded): String? = when {
    input.links.isEmpty() -> "Give at least one link (see search_link_targets)."
    input.page != null && input.links.size > 1 -> "Give one link at a time with 'page'."
    else -> null
}

/** Writes the mentions at the end of the description of a task, each once. */
internal suspend fun McpToolKit.addLinks(input: LinksAdded): Result<JsonElement> = loaded { plan ->
    val task = plan.findTask(input.taskUid) ?: return@loaded noTask()
    requestProblem(input)?.let { return@loaded invalid(it) }
    val index = when (val read = core.mentions.index()) {
        is Result.Fail -> return@loaded read
        is Result.Ok -> read.data
    }
    // The same thing on another page is another link.
    val there = MentionSyntax.find(task.description).map { it.mention.ref to it.mention.page }.toMutableSet()
    val added = mutableListOf<String>()
    for (asked in input.links) {
        val target = index.targetOf(asked)
            ?: return@loaded invalid("There is nothing to link at '$asked' (see search_link_targets).")
        pageProblem(target, input.page)?.let { return@loaded invalid(it) }
        val mention = when (val made = mentionOf(target)) {
            is Result.Fail -> return@loaded made
            is Result.Ok -> made.data
        }
        if (there.add(mention.ref to input.page)) {
            added += MentionSyntax.markdown(mention.copy(page = input.page))
        }
    }
    val lines = listOf(task.description.trimEnd()).filter { it.isNotEmpty() } + added
    val draft = TaskDraft(
        task.subjectUid,
        task.laneUid,
        task.title,
        task.markers,
        if (added.isEmpty()) task.description else lines.joinToString("\n"),
        task.tags,
        task.due?.date.orEmpty(),
        task.parent?.uid,
    )
    changed(core.planning.editTask(task.uid, draft)) { after ->
        after.findTask(task.uid)?.let { Result.Ok(buildJsonObject { put("task", after.taskJson(it)) }) } ?: noTask()
    }
}

/**
 * The answer with, in every description that mentions something, the current names, and next to it `links`: what
 * each mention points to and whether it is still there.
 */
internal suspend fun McpToolKit.withLinks(answer: JsonElement): JsonElement {
    if (!answer.mentions()) return answer
    val index = (core.mentions.index() as? Result.Ok)?.data ?: return answer
    return described(answer, index)
}

private fun JsonElement.mentions(): Boolean = when (this) {
    is JsonObject -> values.any { it.mentions() }
    is JsonArray -> any { it.mentions() }
    is JsonPrimitive -> isString && "mind://" in content
}

private fun described(element: JsonElement, index: MentionIndex): JsonElement = when (element) {
    is JsonArray -> JsonArray(element.map { described(it, index) })

    is JsonObject -> {
        val inside = element.mapValues { (_, value) -> described(value, index) }
        val text = (element["description"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val found = text?.let { MentionSyntax.find(it) }.orEmpty()
        if (text == null || found.isEmpty()) {
            JsonObject(inside)
        } else {
            val links = found.map { linkJson(it.mention, index) }
            val named = JsonPrimitive(MentionSyntax.relabel(text) { index.name(it) })
            JsonObject(inside + ("description" to named) + ("links" to JsonArray(links)))
        }
    }

    is JsonPrimitive -> element
}

private fun linkJson(mention: Mention, index: MentionIndex): JsonObject {
    val resolved = index.resolve(mention.ref)
    return buildJsonObject {
        put("type", mention.ref.kind.wire)
        put("name", resolved.target?.name ?: mention.label)
        put("status", resolved.status.name.lowercase())
        put("ref", MentionSyntax.uri(mention.ref))
        mention.page?.let { put("page", it) }
        resolved.target?.workspaceId?.let { put("workspaceId", it) }
        resolved.target?.materialId?.let { put("materialId", it) }
    }
}
