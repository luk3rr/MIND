/*
 * Filename: McpHistoryTools.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.planning.CardHistory
import com.luk3rr.mind.core.planning.LaneSpot
import com.luk3rr.mind.core.planning.LaneTime
import com.luk3rr.mind.core.planning.TaskEventKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val TIMES_ABOUT = "Times are in seconds and only what was recorded counts: cards older than the " +
    "history have 'historyComplete' false and no time before their first recorded move."

private val PERIOD_ARGS = arrayOf(
    Arg("from", STR, "First day of the period (yyyy-mm-dd, local) or an ISO instant in UTC", false),
    Arg("to", STR, "Last day of the period, included, or an ISO instant in UTC", false),
)

private val PAGE_ARGS = arrayOf(
    Arg("limit", INT, "Most entries (default $DEFAULT_LIMIT, up to $MAX_LIMIT)", false),
    Arg("offset", INT, "Entries to skip", false),
)

@Serializable
internal data class CardHistoryQuery(
    val taskUid: String? = null,
    val id: String? = null,
    val subject: String? = null,
    val subjectUid: String? = null,
    val limit: Int = DEFAULT_LIMIT,
    val offset: Int = 0,
)

@Serializable
internal data class HistoryQuery(
    val from: String? = null,
    val to: String? = null,
    val subject: String? = null,
    val subjectUid: String? = null,
    val lane: String? = null,
    val origin: String? = null,
    val kind: String? = null,
    val limit: Int = DEFAULT_LIMIT,
    val offset: Int = 0,
)

@Serializable
internal data class FlowQuery(
    val from: String? = null,
    val to: String? = null,
    val subject: String? = null,
    val subjectUid: String? = null,
    val lane: String? = null,
    val state: String? = null,
    val limit: Int = DEFAULT_LIMIT,
    val offset: Int = 0,
)

internal fun McpToolKit.planHistoryTools(): List<McpTool> = listOf(
    planTool(
        "get_plan_task_history",
        "The history of one card, archived or not, named by taskUid or id: when it was created, moved (from and to " +
            "which column), edited (which fields, never the content), archived and restored, and whether a person " +
            "(manual) or an AI client (mcp) did it; the time in each column, when work started, when it was " +
            "completed and the lead time. Events newest first. " +
            TIMES_ABOUT,
        schemaOf(
            Arg("taskUid", STR, "The card: its uid or its id, such as PORT-12", false),
            Arg("id", STR, "Or the id shown on the card: PORT-12, or 12 together with the subject", false),
            *SUBJECT_ARGS,
            *PAGE_ARGS,
        ),
        writes = false,
    ) { args -> decode<CardHistoryQuery>(args) { cardHistory(it) } },
    planTool(
        "list_plan_history",
        "What happened to the cards, newest first: created, moved, edited, archived and restored events, for " +
            "measuring how study flows. Filters are optional and all hold; 'lane' matches the column left or reached.",
        schemaOf(
            *PERIOD_ARGS,
            *SUBJECT_ARGS,
            Arg("lane", STR, "Column name", false),
            Arg("origin", STR, "manual (done on a screen) or mcp (done by an AI client)", false),
            Arg("kind", STR, "created, moved, edited, archived or restored", false),
            *PAGE_ARGS,
        ),
        writes = false,
    ) { args -> decode<HistoryQuery>(args) { historyList(it) } },
    planTool(
        "list_plan_flow",
        "How long cards stay in each column: per card the time in each column, start, completion and lead time, " +
            "with totals per column and the number completed. With a period, only the time spent and the cards " +
            "completed inside it count. $TIMES_ABOUT",
        schemaOf(
            *PERIOD_ARGS,
            *SUBJECT_ARGS,
            Arg("lane", STR, "Only the time in the column of this name", false),
            Arg("state", STR, "Only cards now in a column of this state: todo, doing or done", false),
            *PAGE_ARGS,
        ),
        writes = false,
    ) { args -> decode<FlowQuery>(args) { flow(it) } },
)

private suspend fun McpToolKit.cardHistory(query: CardHistoryQuery): Result<JsonElement> = loaded { plan ->
    val name = listOfNotNull(query.taskUid, query.id).singleOrNull()?.trim()
        ?: return@loaded invalid("Say the card with either taskUid or id.")
    val histories = when (val found = core.planning.cardHistories()) {
        is Result.Fail -> return@loaded found
        is Result.Ok -> found.data
    }
    // A card that is there is found as by get_plan_task; an archived one by its uid or id.
    val live = plan.findOne(PlanTaskFind(query.taskUid, query.id, query.subject, query.subjectUid))
    val card = when (live) {
        is Result.Ok -> histories.firstOrNull { it.uid == live.data.uid }
        is Result.Fail -> histories.singleOrNull { it.archived && (it.uid == name || it.id == name.uppercase()) }
    } ?: return@loaded (live as? Result.Fail ?: noTask())
    val newest = card.events.asReversed().map { eventJson(it, card, named = false) }
    Result.Ok(paged(summaryJson(card), "events", newest, query.limit, query.offset))
}

private suspend fun McpToolKit.historyList(query: HistoryQuery): Result<JsonElement> {
    val kind = query.kind?.let { wanted ->
        TaskEventKind.entries.firstOrNull { it.name.equals(wanted, ignoreCase = true) }
            ?: return invalid("kind must be created, moved, edited, archived or restored.")
    }
    if (query.origin != null && query.origin.lowercase() !in setOf("manual", "mcp")) {
        return invalid("origin must be manual or mcp.")
    }
    return histories(query.from, query.to) { all, window ->
        val found = all.onBoard(query.subjectUid, query.subject).flatMap { card ->
            // A restored card carries the events of the one it came from, which are listed under that one.
            card.events.filter { it.taskUid == card.uid }.map { it to card }
        }.filter { (event, _) ->
            event.at in window &&
                (kind == null || event.kind == kind) &&
                (query.origin == null || event.origin.name.equals(query.origin, ignoreCase = true)) &&
                (query.lane == null || event.from.isNamed(query.lane) || event.to.isNamed(query.lane))
        }.sortedByDescending { it.first.at }
        val entries = found.map { (event, card) -> eventJson(event, card, named = true) }
        Result.Ok(paged(JsonObject(emptyMap()), "events", entries, query.limit, query.offset))
    }
}

private suspend fun McpToolKit.flow(query: FlowQuery): Result<JsonElement> {
    val state = query.state?.let { laneState(it) ?: return invalid("state must be todo, doing or done.") }
    return histories(query.from, query.to) { all, window ->
        val periodic = query.from != null || query.to != null
        val cards = all.onBoard(query.subjectUid, query.subject)
            .filter { !it.superseded && (state == null || it.state == state) }
            .map { card -> card to card.times.inColumn(query.lane) }
            .filter { (card, times) ->
                when {
                    query.lane != null -> times.any { it.seconds > 0 || it.current }
                    periodic -> times.any { it.seconds > 0 } || card.events.any { it.at in window }
                    else -> true
                }
            }
        val done = cards.map { it.first }.filter { card -> card.completedAt?.let { it in window } == true }
        val leads = done.mapNotNull { it.leadSeconds }
        val head = buildJsonObject {
            put("completed", done.size)
            put("averageLeadTimeSeconds", leads.takeIf { it.isNotEmpty() }?.average()?.toLong().json())
            put("totals", totalsJson(cards.flatMap { it.second }))
        }
        val entries = cards.map { (card, times) -> JsonObject(summaryJson(card) + ("timeInLanes" to timesJson(times))) }
        Result.Ok(paged(head, "cards", entries, query.limit, query.offset))
    }
}

private fun List<LaneTime>.inColumn(name: String?) =
    filter { name == null || it.lane.equals(name.trim(), ignoreCase = true) }

/** The instants of a period, compared as written: ISO instants in UTC sort as text. */
private class Window(private val from: String?, private val to: String?) {
    operator fun contains(at: String) = (from == null || at >= from) && (to == null || at < to)
}

/** Runs [use] on the histories, with the times counted inside the period asked. */
private suspend fun McpToolKit.histories(
    from: String?,
    to: String?,
    use: (List<CardHistory>, Window) -> Result<JsonElement>,
): Result<JsonElement> = when (val found = core.planning.cardHistories(from, to)) {
    is Result.Fail -> found

    is Result.Ok -> when (val period = core.planning.period(from, to)) {
        is Result.Fail -> period

        is Result.Ok -> use(
            found.data,
            Window(period.data.first?.let(Iso::format), period.data.second?.let(Iso::format)),
        )
    }
}

private fun List<CardHistory>.onBoard(subjectUid: String?, subject: String?) = filter {
    (subjectUid == null || it.subjectUid == subjectUid) &&
        (subject == null || it.subject.equals(subject.trim(), ignoreCase = true))
}

private fun LaneSpot?.isNamed(name: String) = this?.lane.equals(name.trim(), ignoreCase = true)
