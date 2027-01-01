/*
 * Filename: Pace.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.metrics

import kotlin.math.ceil

private const val HOUR = 3600.0
private const val MINUTES_IN_HOUR = 60.0

/** The windows the pace is told for, in study days, today included. */
val PACE_WINDOWS = listOf(7, 14, 28)

/** The window the current pace of a projection comes from. */
const val PROJECTION_WINDOW = 14

private const val READING = "reading"

/**
 * What was read in the last [days] study days of the documents that have pages. [measuredDays] leaves out the days
 * before pages were recorded.
 */
data class PaceWindow(
    val days: Int,
    val from: String,
    val to: String,
    val measuredDays: Int,
    val pages: Int,
    val seconds: Int,
) {
    val pagesPerHour: Double? get() = if (seconds > 0) pages * HOUR / seconds else null

    val pagesPerDay: Double? get() = if (measuredDays > 0) pages.toDouble() / measuredDays else null

    val minutesPerDay: Double? get() = if (measuredDays > 0) seconds / MINUTES_IN_HOUR / measuredDays else null
}

fun ReadingFacts.window(today: String, days: Int, wanted: (DocKey) -> Boolean): PaceWindow {
    val from = plusDays(today, 1 - days)
    val start = trackingSince?.let { maxOf(it, from) }?.takeIf { it <= today }
    fun counts(doc: DocKey?) = doc != null && documents[doc]?.paged == true && wanted(doc)
    val read = pages.filter { start != null && it.day in start..today && counts(it.doc) }.sumOf { it.pages.count }
    val seconds = time
        .filter { start != null && it.day in start..today && it.source == READING && counts(it.doc) }
        .sumOf { it.seconds }
    val measured = start?.let { daysBetween(it, today) + 1 } ?: 0
    return PaceWindow(days, from, today, measured, read, seconds)
}

/** How far the reading of one document got; [remaining] is `null` when its pages are not known. */
data class DocProgress(val doc: Document, val done: Int?, val remaining: Int?)

/**
 * The pages already behind: all of them once read, else the furthest of where the reader is and what was recorded, so
 * that going back to look something up does not undo the way. A record that reached the end of a document no longer
 * marked as read is a reading the person started over, and does not count.
 */
fun ReadingFacts.progressOf(doc: Document): DocProgress {
    val total = doc.pages?.takeIf { doc.paged && it > 0 }
    if (total == null) return DocProgress(doc, null, 0.takeIf { doc.read })
    if (doc.read) return DocProgress(doc, total, 0)
    val furthest = pages.filter { it.doc == doc.key }.mapNotNull { it.pages.last }.maxOrNull()?.takeIf { it < total }
    val done = maxOf((doc.lastPage ?: 1) - 1, furthest ?: 0).coerceIn(0, total)
    return DocProgress(doc, done, total - done)
}

/** The pages left of a set of documents, each counted once. */
data class Remaining(val pages: Int, val documents: Int, val unknownDocuments: Int)

fun ReadingFacts.remaining(docs: Collection<DocKey>): Remaining {
    val left = docs.toSet().mapNotNull { documents[it] }.map { progressOf(it).remaining }
    return Remaining(left.sumOf { it ?: 0 }, left.size, left.count { it == null })
}

/** What it takes to end [remaining] pages before a date, against the pace of the last days. */
data class Projection(
    val targetDate: String,
    /** Study days from today until the day before the target. */
    val daysLeft: Int,
    val remainingPages: Int,
    val requiredPagesPerDay: Double,
    val requiredMinutesPerDay: Double?,
    val currentPagesPerDay: Double?,
    /** Current over required: 1 or more is enough. */
    val paceRatio: Double?,
    val onPace: Boolean?,
    /** The day the pages end at the current pace; `null` when nothing is being read. */
    val projectedFinish: String?,
)

/** [pagesPerHour] turns pages into minutes; [window] gives the current pages per day. */
fun project(remaining: Int, today: String, target: String, window: PaceWindow, pagesPerHour: Double?): Projection {
    val daysLeft = maxOf(daysBetween(today, target), 1)
    val required = remaining.toDouble() / daysLeft
    val current = window.pagesPerDay
    val speed = pagesPerHour?.takeIf { it > 0 }
    return Projection(
        target,
        daysLeft,
        remaining,
        required,
        speed?.let { required / it * MINUTES_IN_HOUR },
        current,
        current?.takeIf { required > 0 }?.let { it / required },
        if (remaining == 0) true else current?.let { it >= required },
        when {
            remaining == 0 -> today
            current == null || current <= 0 -> null
            else -> plusDays(today, ceil(remaining / current).toInt())
        },
    )
}
