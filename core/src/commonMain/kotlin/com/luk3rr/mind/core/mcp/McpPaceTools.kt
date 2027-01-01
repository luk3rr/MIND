/*
 * Filename: McpPaceTools.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.mentions.MentionIndex
import com.luk3rr.mind.core.metrics.DocKey
import com.luk3rr.mind.core.metrics.PACE_WINDOWS
import com.luk3rr.mind.core.metrics.PROJECTION_WINDOW
import com.luk3rr.mind.core.metrics.ReadingFacts
import com.luk3rr.mind.core.metrics.WorkspaceFacts
import com.luk3rr.mind.core.metrics.daysBetween
import com.luk3rr.mind.core.metrics.plusDays
import com.luk3rr.mind.core.metrics.progressOf
import com.luk3rr.mind.core.metrics.remaining
import com.luk3rr.mind.core.metrics.window
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.core.planning.TaskView
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The marker of the cards of theory, unless a call names another. */
private const val THEORY = "Teoria"
private const val PAST_TARGET = "targetDate: write a date after today as yyyy-mm-dd."

@Serializable
internal data class PaceQuery(
    val targetDate: String? = null,
    val marker: String = THEORY,
    val workspaceId: Int? = null,
    val materialId: Int? = null,
    val bookUid: String? = null,
    val taskUid: String? = null,
    val id: String? = null,
    val subject: String? = null,
    val subjectUid: String? = null,
    val includeDone: Boolean = false,
    val limit: Int? = null,
    val offset: Int = 0,
) {
    val scope get() = ScopeArgs(workspaceId, materialId, bookUid, taskUid, id, subjectUid, subject)

    /** Whether a listing of cards has one of [cardSubject], [done] or not. */
    fun lists(cardSubject: SubjectView, done: Boolean): Boolean {
        val here = workspaceId == null || cardSubject.workspace?.id == workspaceId
        val ofSubject = subjectUid == null || cardSubject.uid == subjectUid
        val called = subject == null || cardSubject.title.equals(subject.trim(), ignoreCase = true)
        return here && ofSubject && called && (includeDone || !done)
    }

    /** With a material or a book asked for, only the cards citing it. */
    fun cites(documents: Collection<DocKey>, wanted: (DocKey) -> Boolean): Boolean =
        (materialId == null && bookUid == null) || documents.any(wanted)
}

/** A card of the plan with the documents it cites. */
private class Card(val subject: SubjectView, val task: TaskView, val done: Boolean, val docs: CardDocuments)

/** The cards with [marker] (every card when it is empty), in the order of the plan. */
private fun McpToolKit.cardsOf(plan: PlanView, index: MentionIndex, marker: String): Result<List<Card>> {
    val wanted = marker.trim()
    val uid = plan.markers.firstOrNull { it.title.equals(wanted, ignoreCase = true) }?.uid
    if (wanted.isNotEmpty() && uid == null) {
        return invalid("Unknown marker '$wanted'. Markers: ${plan.markers.joinToString { it.title }}.")
    }
    return Result.Ok(
        plan.subjects.flatMap { subject ->
            subject.lanes.flatMap { lane ->
                lane.tasks.filter { uid == null || uid in it.markers }.map {
                    Card(subject, it, lane.state == LaneState.DONE, documentsOf(plan.withSubtasks(it), index))
                }
            }
        },
    )
}

/** What the documents of the cards still to be done are. */
private fun List<Card>.openDocuments(): Set<DocKey> = filter { !it.done }.flatMap { it.docs.docs }.toSet()

private fun McpToolKit.context(facts: ReadingFacts, targetDate: String?): Result<PaceContext> {
    val today = core.studyDay(0)
    if (targetDate != null && (!isDate(targetDate) || targetDate <= today)) return invalid(PAST_TARGET)
    val speed = PACE_WINDOWS.sortedDescending()
        .firstNotNullOfOrNull { facts.window(today, it) { true }.pagesPerHour?.takeIf { pace -> pace > 0 } }
    return Result.Ok(PaceContext(facts, today, targetDate, speed))
}

private class PaceInputs(val context: PaceContext, val wanted: (DocKey) -> Boolean)

private suspend fun McpToolKit.paceInputs(query: PaceQuery): Result<PaceInputs> {
    val facts = when (val found = core.metrics.facts()) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    return context(facts, query.targetDate).flatMap { context ->
        documentFilter(query.scope, false, facts).map { PaceInputs(context, it) }
    }
}

private fun JsonObjectBuilder.head(context: PaceContext) {
    put("today", context.today)
    put("pagesTrackedSince", context.facts.trackingSince)
    unavailable(context.facts.unavailable)
}

private fun materialsOf(facts: ReadingFacts, workspaceId: Int): List<DocKey> = facts.documents.values
    .filter { it.paged && (it.key as? DocKey.Material)?.workspaceId == workspaceId }
    .map { it.key }

private fun JsonObjectBuilder.workspace(context: PaceContext, workspace: WorkspaceFacts, cards: List<Card>) {
    val own = cards.filter { it.subject.workspace?.id == workspace.id }
    val books = own.flatMap { it.docs.docs }.filterIsInstance<DocKey.Book>().toSet()
    val wanted = { doc: DocKey -> doc in books || (doc is DocKey.Material && doc.workspaceId == workspace.id) }
    val theory = own.openDocuments()
    put("workspaceId", workspace.id)
    put("workspace", workspace.name)
    windows(context, wanted)
    val materials = materialsOf(context.facts, workspace.id)
    remainingOf(context, "materials", context.facts.remaining(materials), wanted)
    put("cards", own.size)
    put("cardsDone", own.count { it.done })
    remainingOf(context, "theory", context.facts.remaining(theory), wanted)
}

private suspend fun McpToolKit.readingPace(query: PaceQuery): Result<JsonElement> {
    val inputs = when (val found = paceInputs(query)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    val context = inputs.context
    val facts = context.facts
    // One document or one card asked for: only its own pages.
    if (query.materialId != null || query.bookUid != null || query.scope.namesCard) {
        val docs = facts.documents.keys.filter(inputs.wanted)
        return Result.Ok(
            buildJsonObject {
                head(context)
                windows(context, inputs.wanted)
                remainingOf(context, "selection", facts.remaining(docs), inputs.wanted)
            },
        )
    }
    return planAndIndex().flatMap { (plan, index) ->
        cardsOf(plan, index, query.marker).map { cards ->
            val active = facts.workspaces.filter {
                !it.archived && (query.workspaceId == null || it.id == query.workspaceId)
            }
            val own = cards.filter { query.workspaceId == null || it.subject.workspace?.id == query.workspaceId }
            buildJsonObject {
                head(context)
                windows(context, inputs.wanted)
                val materials = active.flatMap { materialsOf(facts, it.id) }
                remainingOf(context, "materials", facts.remaining(materials), inputs.wanted)
                put("cards", own.size)
                put("cardsDone", own.count { it.done })
                remainingOf(context, "theory", facts.remaining(own.openDocuments()), inputs.wanted)
                put("workspaces", JsonArray(active.map { buildJsonObject { workspace(context, it, cards) } }))
            }
        }
    }
}

private fun cardJson(context: PaceContext, card: Card): JsonObject = buildJsonObject {
    val facts = context.facts
    val docs = card.docs.docs.mapNotNull { facts.documents[it] }
    val keys = docs.map { it.key }.toSet()
    val progress = docs.map { facts.progressOf(it) }
    put("uid", card.task.uid)
    put("cardId", card.task.id)
    put("title", card.task.title)
    put("subject", card.subject.title)
    put("workspaceId", card.subject.workspace?.id)
    put("done", card.done)
    // A card with nothing to read from, or nothing known about it, has no count rather than none left.
    val left = progress.mapNotNull { it.remaining }
    val remaining = when {
        card.done -> 0
        left.isEmpty() -> null
        else -> left.sum()
    }
    put("remainingPages", remaining)
    put("documentsWithUnknownPages", progress.count { it.remaining == null })
    if (card.docs.unresolved > 0) put("documentsNotFound", card.docs.unresolved)
    put(
        "documents",
        JsonArray(
            progress.map { entry ->
                buildJsonObject {
                    document(facts, entry.doc)
                    put("pages", entry.doc.pages)
                    put("pagesBehind", entry.done)
                    put("remainingPages", entry.remaining)
                    put("read", entry.doc.read)
                    put("readAt", entry.doc.readAt)
                }
            },
        ),
    )
    val recent = facts.window(context.today, PROJECTION_WINDOW) { it in keys }
    val since = plusDays(context.today, 1 - PROJECTION_WINDOW)
    val reading = facts.time.filter { it.source == "reading" && it.doc in keys }
    put("totalSeconds", reading.sumOf { it.seconds })
    put("secondsLast14Days", reading.filter { it.day in since..context.today }.sumOf { it.seconds })
    put("pagesLast14Days", recent.pages)
    val target = context.targetDate
    if (target != null && remaining != null) {
        put("requiredPagesPerDay", (remaining.toDouble() / daysBetween(context.today, target)).rounded())
    }
}

private suspend fun McpToolKit.cardProgress(query: PaceQuery): Result<JsonElement> {
    val inputs = when (val found = paceInputs(query.copy(taskUid = null, id = null))) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    return planAndIndex().flatMap { (plan, index) ->
        val named = if (query.scope.namesCard) {
            val find = PlanTaskFind(query.taskUid, query.id, query.subject, query.subjectUid)
            when (val found = plan.findOne(find)) {
                is Result.Fail -> return@flatMap found
                is Result.Ok -> found.data.uid
            }
        } else {
            null
        }
        // A card named is shown whatever its marker and lane are.
        cardsOf(plan, index, if (named == null) query.marker else "").map { all ->
            val cards = all.filter { if (named != null) it.task.uid == named else query.lists(it.subject, it.done) }
                .filter { query.cites(it.docs.docs, inputs.wanted) }
            val head = buildJsonObject {
                head(inputs.context)
                put("targetDate", query.targetDate)
            }
            paged(head, "cards", cards.map { cardJson(inputs.context, it) }, query.offset, query.limit)
        }
    }
}

private val PACE_ARGS = arrayOf(
    Arg("targetDate", STR, "A date to end by, yyyy-mm-dd: adds what it takes against the current pace", false),
    Arg("marker", STR, "The marker of the theory cards (default $THEORY; \"\" for every card)", false),
    *SCOPE_ARGS,
)

internal fun McpToolKit.paceTools(): List<McpTool> = listOf(
    McpTool(
        "reading_pace",
        "Reading pace of the last 7, 14 and 28 study days (pages per hour, pages and minutes per day), pages left " +
            "by workspace (materials, and theory cards of the plan) and, with targetDate, the pages per day needed " +
            "against the current pace.",
        schemaOf(*PACE_ARGS),
        writes = false,
    ) { args -> decode<PaceQuery>(args) { readingPace(it) } },
    McpTool(
        "card_progress",
        "The theory cards of the plan with the documents each cites (whole documents), the pages left in them, the " +
            "reading time and, with targetDate, the pages per day needed. Done cards only with includeDone.",
        schemaOf(
            *PACE_ARGS,
            Arg("includeDone", BOOL, "Also the cards in a done lane", false),
            Arg("limit", INT, "Most cards (default $DEFAULT_ROWS)", false),
            Arg("offset", INT, "Cards to skip", false),
        ),
        writes = false,
    ) { args -> decode<PaceQuery>(args) { cardProgress(it) } },
)
