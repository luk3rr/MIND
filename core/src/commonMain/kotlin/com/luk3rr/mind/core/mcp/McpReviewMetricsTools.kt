/*
 * Filename: McpReviewMetricsTools.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.clock.instantOf
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.metrics.Grouping
import com.luk3rr.mind.core.metrics.ReviewFacts
import com.luk3rr.mind.core.metrics.WorkspaceReviews
import com.luk3rr.mind.core.metrics.plusDays
import com.luk3rr.mind.core.metrics.startOf
import com.luk3rr.mind.core.store.DayAnswers
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val DAY_MS = 86_400_000L
private const val DEFAULT_RANGE = 84

@Serializable
internal data class DueQuery(val workspaceId: Int? = null, val includeArchived: Boolean = false)

@Serializable
internal data class AccuracyQuery(
    val from: String? = null,
    val to: String? = null,
    val days: Int? = null,
    val groupBy: String = "week",
    val workspaceId: Int? = null,
    val includeArchived: Boolean = false,
    val limit: Int? = null,
    val offset: Int = 0,
)

/** The workspaces a call is about: the one named, or every one (archived ones only when asked). */
private fun McpToolKit.chosen(
    facts: ReviewFacts,
    workspaceId: Int?,
    includeArchived: Boolean,
): Result<List<WorkspaceReviews>> {
    if (workspaceId == null) return Result.Ok(facts.workspaces.filter { includeArchived || !it.archived })
    val named = facts.workspaces.filter { it.id == workspaceId }
    return if (named.isEmpty()) invalid("Unknown workspaceId $workspaceId.") else Result.Ok(named)
}

private fun dueJson(facts: ReviewFacts, workspace: WorkspaceReviews): JsonObject = buildJsonObject {
    val overdue = workspace.due.count { it < facts.dayStart }
    val oldest = workspace.due.firstOrNull()
    put("workspaceId", workspace.id)
    put("workspace", workspace.name)
    put("overdue", overdue)
    put("dueToday", workspace.due.size - overdue)
    put("oldestDue", oldest)
    // Study days since the one the oldest card should have been reviewed on; 0 when it is today's.
    val behind = oldest?.let { instantOf(facts.dayStart) - instantOf(it) } ?: 0
    put("oldestOverdueDays", if (behind > 0) (behind + DAY_MS - 1) / DAY_MS else 0)
}

private suspend fun McpToolKit.dueReviews(query: DueQuery): Result<JsonElement> {
    val today = core.studyDay(0)
    return core.metrics.reviews(today).flatMap { facts ->
        chosen(facts, query.workspaceId, query.includeArchived).map { workspaces ->
            val overdue = workspaces.sumOf { workspace -> workspace.due.count { it < facts.dayStart } }
            buildJsonObject {
                put("today", today)
                put("overdue", overdue)
                put("dueToday", workspaces.sumOf { it.due.size } - overdue)
                put("workspaces", JsonArray(workspaces.map { dueJson(facts, it) }))
                unavailable(facts.unavailable)
            }
        }
    }
}

/** The card reviews and the question answers of [answers], each with its share of good ones. */
private fun JsonObjectBuilder.accuracy(answers: List<DayAnswers>) {
    for ((key, questions) in listOf("cards" to false, "questions" to true)) {
        val some = answers.filter { it.questions == questions }
        val total = some.sumOf { it.total }
        val good = some.sumOf { it.good }
        put(
            key,
            buildJsonObject {
                put("total", total)
                put("good", good)
                put("accuracy", if (total == 0) null else (good.toDouble() / total).rounded())
            },
        )
    }
}

private class Answered(val workspace: WorkspaceReviews, val answer: DayAnswers)

private fun List<Answered>.byTopic(): List<Pair<Answered, List<DayAnswers>>> =
    groupBy { it.workspace.id to it.answer.topic }
        .values
        .map { group -> group.first() to group.map { it.answer } }
        .sortedWith(compareBy({ it.first.workspace.id }, { it.first.answer.topic.orEmpty() }))

private fun JsonObjectBuilder.topic(entry: Answered) {
    put("workspaceId", entry.workspace.id)
    put("workspace", entry.workspace.name)
    put("topic", entry.answer.topic)
}

private class Span(val from: String, val to: String, val grouping: Grouping)

private fun McpToolKit.spanOf(query: AccuracyQuery): Result<Span> {
    val grouping = Grouping.entries.firstOrNull { it.name.equals(query.groupBy.trim(), ignoreCase = true) }
        ?: return invalid("groupBy: use day, week or month.")
    return dayRange(query.from, query.to, query.days).map { (start, end) ->
        val to = end ?: core.studyDay(0)
        Span(start ?: plusDays(to, 1 - DEFAULT_RANGE), to, grouping)
    }
}

private fun accuracyJson(
    query: AccuracyQuery,
    span: Span,
    facts: ReviewFacts,
    chosen: List<WorkspaceReviews>,
): JsonObject {
    val answered = chosen.flatMap { workspace ->
        workspace.answers.filter { it.day >= span.from && it.day <= span.to }.map { Answered(workspace, it) }
    }
    val head = buildJsonObject {
        put("from", span.from)
        put("to", span.to)
        put("groupBy", span.grouping.name.lowercase())
        accuracy(answered.map { it.answer })
        put(
            "topics",
            JsonArray(
                answered.byTopic().map { (first, answers) ->
                    buildJsonObject {
                        topic(first)
                        accuracy(answers)
                    }
                },
            ),
        )
        unavailable(facts.unavailable)
    }
    val rows = answered.groupBy { span.grouping.startOf(it.answer.day) }.toList().sortedBy { it.first }
        .flatMap { (start, some) ->
            some.byTopic().map { (first, answers) ->
                buildJsonObject {
                    put("start", start)
                    topic(first)
                    accuracy(answers)
                }
            }
        }
    return paged(head, "periods", rows, query.offset, query.limit)
}

private suspend fun McpToolKit.studyAccuracy(query: AccuracyQuery): Result<JsonElement> =
    spanOf(query).flatMap { span ->
        core.metrics.reviews(span.from).flatMap { facts ->
            chosen(facts, query.workspaceId, query.includeArchived).map { accuracyJson(query, span, facts, it) }
        }
    }

internal fun McpToolKit.reviewMetricsTools(): List<McpTool> = listOf(
    McpTool(
        "due_reviews",
        "Review cards waiting in each workspace: overdue (due before today), due today, and the oldest. " +
            "Cards never studied do not count.",
        schemaOf(
            Arg("workspaceId", INT, "Only this workspace", false),
            Arg("includeArchived", BOOL, "Also archived workspaces", false),
        ),
        writes = false,
    ) { args -> decode<DueQuery>(args) { dueReviews(it) } },
    McpTool(
        "study_accuracy",
        "Accuracy by workspace and topic, card reviews (good: Hard or better) apart from questions: totals and " +
            "by day, week or month. Default: the last $DEFAULT_RANGE study days by week.",
        schemaOf(
            *DAY_ARGS,
            Arg("groupBy", STR, "day, week (default) or month", false),
            Arg("workspaceId", INT, "Only this workspace", false),
            Arg("includeArchived", BOOL, "Also archived workspaces", false),
            Arg("limit", INT, "Most rows (default $DEFAULT_ROWS)", false),
            Arg("offset", INT, "Rows to skip", false),
        ),
        writes = false,
    ) { args -> decode<AccuracyQuery>(args) { studyAccuracy(it) } },
)
