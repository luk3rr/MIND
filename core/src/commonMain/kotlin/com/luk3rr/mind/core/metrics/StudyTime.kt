/*
 * Filename: StudyTime.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.metrics

enum class Grouping { DAY, WEEK, MONTH }

private const val MONTH_LENGTH = 7

/** The first day of the day, week or month [day] is in. */
fun Grouping.startOf(day: String): String = when (this) {
    Grouping.DAY -> day
    Grouping.WEEK -> weekStart(day)
    Grouping.MONTH -> day.take(MONTH_LENGTH) + "-01"
}

/** One day, week (from Monday) or month of study. */
data class StudyPeriod(
    val start: String,
    val end: String,
    /** The days of the period inside what was asked. */
    val days: Int,
    val seconds: Int,
    val bySource: Map<String, Int>,
    val studiedDays: Int,
    val goalDays: Int,
)

/** The seconds of each study day, by source, of the intervals [wanted]. */
fun ReadingFacts.secondsByDay(wanted: (TimeSlice) -> Boolean): Map<String, Map<String, Int>> =
    time.filter(wanted).groupBy { it.day }.mapValues { (_, slices) ->
        slices.groupBy { it.source }.mapValues { (_, same) -> same.sumOf { it.seconds } }
    }

/** The periods from [from] to [to], oldest first; a day meets the goal with at least [goalSeconds], when above zero. */
fun studyPeriods(
    byDay: Map<String, Map<String, Int>>,
    from: String,
    to: String,
    grouping: Grouping,
    goalSeconds: Int,
): List<StudyPeriod> = (dayNumber(from)..dayNumber(to)).map(::dateOf)
    .groupBy { grouping.startOf(it) }
    .map { (_, days) ->
        val sources = mutableMapOf<String, Int>()
        days.forEach { day -> byDay[day]?.forEach { sources.merge(it.key, it.value, Int::plus) } }
        val totals = days.map { day -> byDay[day]?.values?.sum() ?: 0 }
        StudyPeriod(
            days.first(),
            days.last(),
            days.size,
            totals.sum(),
            sources,
            totals.count { it > 0 },
            if (goalSeconds > 0) totals.count { it >= goalSeconds } else 0,
        )
    }

/** Consecutive days: the run that ends today (or yesterday, while today has none yet) and the longest one. */
data class Streak(val current: Int, val longest: Int)

fun streakOf(days: Collection<String>, today: String): Streak {
    val numbers = days.map(::dayNumber).toSet()
    var longest = 0
    for (start in numbers.filter { it - 1 !in numbers }) {
        var length = 1
        while (start + length in numbers) length++
        longest = maxOf(longest, length)
    }
    val end = dayNumber(today).let { if (it in numbers) it else it - 1 }
    var current = 0
    while (end - current in numbers) current++
    return Streak(current, longest)
}
