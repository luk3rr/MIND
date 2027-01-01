/*
 * Filename: McpStudyTimeTools.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.metrics.Grouping
import com.luk3rr.mind.core.metrics.ReadingFacts
import com.luk3rr.mind.core.metrics.StudyPeriod
import com.luk3rr.mind.core.metrics.daysBetween
import com.luk3rr.mind.core.metrics.secondsByDay
import com.luk3rr.mind.core.metrics.streakOf
import com.luk3rr.mind.core.metrics.studyPeriods
import com.luk3rr.mind.core.time.wire
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val DEFAULT_RANGE = 28
private const val SECONDS_IN_MINUTE = 60
private const val SECONDS_IN_HOUR = 3600.0
private const val MAX_RANGE = 3660
private const val DEFAULT_GOAL_MINUTES = 60
private const val MAX_GOAL_MINUTES = 1440
private const val MAX_WEEKLY_HOURS = 168.0
private const val DAYS_IN_WEEK = 7

@Serializable
internal data class StudyTimeQuery(
    val from: String? = null,
    val to: String? = null,
    val days: Int? = null,
    val groupBy: String = "week",
    val workspaceId: Int? = null,
    val dailyGoalMinutes: Int? = null,
    val weeklyGoalHours: Double? = null,
    val includeArchived: Boolean = false,
    val limit: Int? = null,
    val offset: Int = 0,
)

private class Goal(val minutes: Int, val source: String)

private fun goalOf(query: StudyTimeQuery, facts: ReadingFacts): Goal {
    val workspace = facts.workspaces.firstOrNull { it.id == query.workspaceId }
    return when {
        query.dailyGoalMinutes != null -> Goal(query.dailyGoalMinutes, "argument")
        workspace != null -> Goal(workspace.dailyGoalMinutes, "workspace")
        else -> Goal(DEFAULT_GOAL_MINUTES, "default")
    }
}

private fun StudyPeriod.json(grouping: Grouping, weeklyGoalHours: Double?): JsonObject = buildJsonObject {
    put("start", start)
    put("end", end)
    put("days", days)
    put("seconds", seconds)
    put("hours", (seconds / SECONDS_IN_HOUR).rounded())
    for (source in TimeSource.entries) put("${source.wire()}Seconds", bySource[source.wire()] ?: 0)
    put("practiceTotalSeconds", listOf(TimeSource.CARDS, TimeSource.PRACTICE).sumOf { bySource[it.wire()] ?: 0 })
    put("studiedDays", studiedDays)
    put("goalDays", goalDays)
    // A week cut by the range keeps the goal of its whole seven days, so the ratio shows how far it is.
    if (grouping == Grouping.WEEK && weeklyGoalHours != null) {
        put("weeklyGoalRatio", (seconds / SECONDS_IN_HOUR / weeklyGoalHours).rounded())
    }
}

/** What a call asks for, once checked. */
private class StudyRange(val grouping: Grouping, val from: String, val to: String)

private fun problemOf(query: StudyTimeQuery): String? = when {
    query.dailyGoalMinutes != null && query.dailyGoalMinutes !in 1..MAX_GOAL_MINUTES ->
        "dailyGoalMinutes: 1 to $MAX_GOAL_MINUTES."

    query.weeklyGoalHours != null && (query.weeklyGoalHours <= 0 || query.weeklyGoalHours > MAX_WEEKLY_HOURS) ->
        "weeklyGoalHours: above 0, up to $MAX_WEEKLY_HOURS."

    Grouping.entries.none { it.name.equals(query.groupBy.trim(), ignoreCase = true) } ->
        "groupBy: use day, week or month."

    else -> null
}

private fun McpToolKit.rangeOf(query: StudyTimeQuery): Result<StudyRange> {
    problemOf(query)?.let { return invalid(it) }
    val grouping = Grouping.entries.first { it.name.equals(query.groupBy.trim(), ignoreCase = true) }
    val today = core.studyDay(0)
    return dayRange(query.from, query.to, query.days).flatMap { (start, end) ->
        val to = minOf(end ?: today, today)
        val from = start ?: core.studyDay(DEFAULT_RANGE - 1)
        when {
            from > to -> invalid("from: it is after to or after today.")
            daysBetween(from, to) >= MAX_RANGE -> invalid("from: at most $MAX_RANGE days.")
            else -> Result.Ok(StudyRange(grouping, from, to))
        }
    }
}

/** The seconds by day of the workspaces a call is about. */
private fun ReadingFacts.studied(query: StudyTimeQuery): Map<String, Map<String, Int>> {
    val archived = workspaces.filter { it.archived }.map { it.id }.toSet()
    // A book is read with no workspace, so its time counts in every one of them, as in the app.
    return secondsByDay { slice ->
        val id = slice.workspaceId
        when {
            id == null -> true
            query.workspaceId != null -> id == query.workspaceId
            else -> query.includeArchived || id !in archived
        }
    }
}

private fun McpToolKit.answer(query: StudyTimeQuery, asked: StudyRange, facts: ReadingFacts): JsonElement {
    val today = core.studyDay(0)
    val byDay = facts.studied(query)
    val goal = goalOf(query, facts)
    val goalSeconds = goal.minutes * SECONDS_IN_MINUTE
    val periods = studyPeriods(byDay, asked.from, asked.to, asked.grouping, goalSeconds)
    val total = periods.sumOf { it.seconds }
    val head = buildJsonObject {
        put("today", today)
        put("from", asked.from)
        put("to", asked.to)
        put("groupBy", asked.grouping.name.lowercase())
        put("dailyGoalMinutes", goal.minutes)
        put("dailyGoalFrom", goal.source)
        put("weeklyGoalHours", query.weeklyGoalHours)
        put("totalSeconds", total)
        put("averageHoursPerWeek", (total / SECONDS_IN_HOUR / periods.sumOf { it.days } * DAYS_IN_WEEK).rounded())
        val streak = streakOf(byDay.filterValues { it.values.sum() > 0 }.keys, today)
        val goalStreak = streakOf(byDay.filterValues { it.values.sum() >= goalSeconds }.keys, today)
        put("currentStreakDays", streak.current)
        put("longestStreakDays", streak.longest)
        put("currentGoalStreakDays", goalStreak.current)
        put("longestGoalStreakDays", goalStreak.longest)
        unavailable(facts.unavailable)
    }
    val rows = periods.map { it.json(asked.grouping, query.weeklyGoalHours) }
    return paged(head, "periods", rows, query.offset, query.limit)
}

private suspend fun McpToolKit.studyTime(query: StudyTimeQuery): Result<JsonElement> =
    rangeOf(query).flatMap { asked -> core.metrics.facts().map { answer(query, asked, it) } }

internal fun McpToolKit.studyTimeTools(): List<McpTool> = listOf(
    McpTool(
        "study_time",
        "Study time by day, week (from Monday) or month, split by source (reading, cards, practice, manual), with " +
            "the days that met the daily goal and the streaks. Default: the last 28 study days by week.",
        schemaOf(
            *DAY_ARGS,
            Arg("groupBy", STR, "day, week (default) or month", false),
            Arg("workspaceId", INT, "Only this workspace (books count in every one)", false),
            Arg("dailyGoalMinutes", INT, "The daily goal to compare with (default: the workspace's, or 60)", false),
            Arg("weeklyGoalHours", "number", "A weekly goal in hours to compare each week with", false),
            Arg("includeArchived", BOOL, "Also archived workspaces", false),
            Arg("limit", INT, "Most periods", false),
            Arg("offset", INT, "Periods to skip", false),
        ),
        writes = false,
    ) { args -> decode<StudyTimeQuery>(args) { studyTime(it) } },
)
