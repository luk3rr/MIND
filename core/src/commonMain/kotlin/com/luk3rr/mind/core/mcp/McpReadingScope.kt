/*
 * Filename: McpReadingScope.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.mentions.MentionIndex
import com.luk3rr.mind.core.mentions.MentionKind
import com.luk3rr.mind.core.mentions.MentionSyntax
import com.luk3rr.mind.core.metrics.DocKey
import com.luk3rr.mind.core.metrics.ReadingFacts
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.TaskView

private const val DATE_LENGTH = 10

/** Which documents a metric is about, as a call names them. */
internal data class ScopeArgs(
    val workspaceId: Int? = null,
    val materialId: Int? = null,
    val bookUid: String? = null,
    val taskUid: String? = null,
    val id: String? = null,
    val subjectUid: String? = null,
    val subject: String? = null,
) {
    val namesCard: Boolean get() = taskUid != null || id != null
}

/** The documents a card mentions, its subtasks included; what cannot be reached is only counted. */
internal data class CardDocuments(val docs: Set<DocKey>, val unresolved: Int)

internal fun documentsOf(tasks: List<TaskView>, index: MentionIndex): CardDocuments {
    var unresolved = 0
    val docs = tasks.flatMap { MentionSyntax.find(it.description) }
        .map { it.mention.ref }
        .filter { it.kind.paged }
        .distinct()
        .mapNotNull { ref ->
            val target = index.resolve(ref).target
            val doc = when {
                target == null -> null
                ref.kind == MentionKind.BOOK -> DocKey.Book(ref.uid)
                else -> DocKey.Material(checkNotNull(target.workspaceId), checkNotNull(target.materialId))
            }
            if (doc == null) unresolved++
            doc
        }
    return CardDocuments(docs.toSet(), unresolved)
}

/** A card with the cards under it. */
internal fun PlanView.withSubtasks(card: TaskView): List<TaskView> =
    listOf(card) + subjects.flatMap { it.tasks }.filter { it.parent?.uid == card.uid }

/** The plan and what its mentions reach, loaded together. */
internal suspend fun McpToolKit.planAndIndex(): Result<Pair<PlanView, MentionIndex>> {
    val plan = when (val loaded = core.planning.load()) {
        is Result.Fail -> return loaded
        is Result.Ok -> loaded.data
    }
    return core.mentions.index().map { plan to it }
}

/**
 * The documents a call is about, or `null` for all of them. A workspace is its materials and the books of the cards of
 * the subjects that lead to it.
 */
internal suspend fun McpToolKit.scopeOf(args: ScopeArgs): Result<Set<DocKey>?> {
    if (args.materialId != null && args.workspaceId == null) return invalid("materialId: give the workspaceId too.")
    val named = listOfNotNull(args.materialId, args.bookUid, args.taskUid ?: args.id)
    if (named.size > 1) return invalid("Give only one of materialId, bookUid or a card (taskUid or id).")
    return when {
        args.materialId != null -> Result.Ok(setOf(DocKey.Material(checkNotNull(args.workspaceId), args.materialId)))

        args.bookUid != null -> Result.Ok(setOf(DocKey.Book(args.bookUid)))

        args.namesCard -> planAndIndex().flatMap { (plan, index) ->
            val find = PlanTaskFind(args.taskUid, args.id, args.subject, args.subjectUid)
            plan.findOne(find).map { documentsOf(plan.withSubtasks(it), index).docs }
        }

        else -> Result.Ok(null)
    }
}

/**
 * Which documents of [facts] a call is about. With no document named, those of archived workspaces are left out unless
 * [includeArchived].
 */
internal suspend fun McpToolKit.documentFilter(
    args: ScopeArgs,
    includeArchived: Boolean,
    facts: ReadingFacts,
): Result<(DocKey) -> Boolean> {
    val named = when (val found = scopeOf(args)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    val workspaceId = args.workspaceId
    return when {
        named != null -> Result.Ok({ it in named })

        workspaceId != null -> booksOf(workspaceId).map { books ->
            { doc: DocKey -> doc in books || (doc is DocKey.Material && doc.workspaceId == workspaceId) }
        }

        else -> {
            val hidden = if (includeArchived) emptySet() else facts.archivedDocuments()
            Result.Ok({ it !in hidden })
        }
    }
}

/** The documents of the workspaces of [facts] that are archived. */
internal fun ReadingFacts.archivedDocuments(): Set<DocKey> {
    val archived = workspaces.filter { it.archived }.map { it.id }.toSet()
    return documents.keys.filter { it is DocKey.Material && it.workspaceId in archived }.toSet()
}

/** The books cited by the cards of the subjects that lead to the workspace [workspaceId]. */
internal suspend fun McpToolKit.booksOf(workspaceId: Int): Result<Set<DocKey>> = planAndIndex().map { (plan, index) ->
    val tasks = plan.subjects.filter { it.workspace?.id == workspaceId }.flatMap { it.tasks }
    documentsOf(tasks, index).docs.filterIsInstance<DocKey.Book>().toSet()
}

internal inline fun <T, R> Result<T>.flatMap(next: (T) -> Result<R>): Result<R> = when (this) {
    is Result.Ok -> next(data)
    is Result.Fail -> this
}

/** Whether [text] is a date that exists, written `yyyy-mm-dd`. */
internal fun isDate(text: String): Boolean = text.length == DATE_LENGTH &&
    runCatching { Iso.format(Iso.parse("${text}T12:00:00.000Z")).startsWith(text) }.getOrDefault(false)
