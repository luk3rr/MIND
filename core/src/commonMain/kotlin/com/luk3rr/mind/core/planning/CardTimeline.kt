/*
 * Filename: planning/CardTimeline.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.fsrs.Iso

private const val SECOND_MS = 1_000L

/** How long a card was in a lane; [current] marks the lane it is in now, whose time is still running. */
data class LaneTime(
    val laneUid: String,
    val lane: String,
    val state: LaneState,
    val seconds: Long,
    val current: Boolean = false,
)

/** The history of one card and the times told from it. Only what was recorded counts: nothing is estimated. */
data class CardHistory(
    val uid: String,
    val id: String?,
    val title: String,
    val subjectUid: String,
    val subject: String,
    /** The lane it is in, or was in when it was archived. */
    val lane: String,
    val state: LaneState?,
    val archived: Boolean,
    val createdAt: String,
    /** Oldest first, with those of the archived card it was restored from. */
    val events: List<TaskEvent>,
    /** In the order the card first reached each lane. */
    val times: List<LaneTime>,
    /** Whether the record begins at the creation of the card; older cards have only what happened later. */
    val fromStart: Boolean,
    /** When it first reached a lane of work in progress. */
    val startedAt: String?,
    /** When it last got done, while it is. */
    val completedAt: String?,
    /** Whether a restored copy took its place. */
    val superseded: Boolean,
) {
    /** From creation to completion. */
    val leadSeconds: Long?
        get() = completedAt?.let { (Iso.parse(it) - Iso.parse(createdAt)).coerceAtLeast(0) / SECOND_MS }
}

/** Builds the histories of the cards from what the planning holds. */
internal object CardTimeline {
    private class Stay(val spot: LaneSpot, val since: Long)

    /** Every card, archived ones included. Only time between [from] and [to] counts, when given. */
    fun of(rows: PlanRows, events: List<TaskEvent>, nowMs: Long, from: Long? = null, to: Long? = null) =
        Board(rows, events, from ?: Long.MIN_VALUE, minOf(to ?: nowMs, nowMs)).cards(nowMs)

    private class Board(val rows: PlanRows, events: List<TaskEvent>, val from: Long, val to: Long) {
        private val byTask = events.groupBy { it.taskUid }
        private val tasks = rows.tasks.associateBy { it.uid }
        private val subjects = rows.subjects.associateBy { it.uid }
        private val lanes = rows.lanes.associateBy { it.uid }
        private val spots = TaskHistory.spots(rows)
        private val replaced = events.mapNotNull { it.previousUid }.toSet()

        fun cards(nowMs: Long): List<CardHistory> = rows.tasks.map { card(it, nowMs) }

        /** The events of a card and of those it was restored from, oldest first, and the first of those cards. */
        private fun chain(uid: String): Pair<List<TaskEvent>, String> {
            val seen = mutableSetOf(uid)
            var root = uid
            var found = byTask[uid].orEmpty()
            while (true) {
                val previous = byTask[root].orEmpty().firstNotNullOfOrNull { it.previousUid }
                if (previous == null || !seen.add(previous)) break
                root = previous
                found = byTask[previous].orEmpty() + found
            }
            // Events of one instant keep the order the kinds are declared in: created, moved, ..., archived.
            return found.sortedWith(compareBy({ it.at }, { it.kind })) to root
        }

        private fun card(task: TaskRow, nowMs: Long): CardHistory {
            val (events, root) = chain(task.uid)
            val spot = spots[task.uid]
            val last = spot ?: events.lastOrNull { it.to != null }?.to
                ?: lanes[task.laneUid]?.let { LaneSpot(task.subjectUid, it.uid, it.title, it.state) }
            val subject = subjects[task.subjectUid]
            return CardHistory(
                uid = task.uid,
                id = CardIds.format(subject?.prefix, task.number),
                title = task.title,
                subjectUid = task.subjectUid,
                subject = subject?.title.orEmpty(),
                lane = last?.let { nameOf(it) }.orEmpty(),
                state = last?.state,
                archived = spot == null,
                createdAt = tasks[root]?.createdAt ?: task.createdAt,
                events = events,
                times = times(events, spot, nowMs),
                fromStart = byTask[root].orEmpty().any { it.kind == TaskEventKind.CREATED },
                startedAt = events.firstOrNull { it.to?.state == LaneState.DOING }?.at,
                completedAt = completedAt(events).takeIf { spot == null || spot.state == LaneState.DONE },
                superseded = task.uid in replaced,
            )
        }

        private fun nameOf(spot: LaneSpot) = lanes[spot.laneUid]?.takeIf { !it.deleted }?.title ?: spot.lane

        private fun times(events: List<TaskEvent>, current: LaneSpot?, nowMs: Long): List<LaneTime> {
            val totals = LinkedHashMap<String, Pair<LaneSpot, Long>>()
            var stay: Stay? = null
            fun close(end: Long) {
                stay?.let {
                    val seconds = (minOf(end, to) - maxOf(it.since, from)).coerceAtLeast(0) / SECOND_MS
                    val before = totals[it.spot.laneUid]?.second ?: 0
                    totals[it.spot.laneUid] = it.spot to before + seconds
                }
                stay = null
            }
            for (event in events) {
                if (event.kind == TaskEventKind.EDITED) continue
                close(Iso.parse(event.at))
                stay = event.to?.let { Stay(it, Iso.parse(event.at)) }
            }
            // The last stay runs until now only while the card is still where the record left it.
            val running = stay?.spot?.laneUid?.takeIf { it == current?.laneUid }
            if (running != null) close(nowMs)
            return totals.map { (laneUid, total) ->
                val (spot, seconds) = total
                LaneTime(laneUid, nameOf(spot), spot.state, seconds, laneUid == running)
            }
        }

        /** A card that was already done when the record began has no known completion. */
        private fun completedAt(events: List<TaskEvent>): String? {
            var done: String? = null
            for (event in events) {
                val into = event.to ?: continue
                if (into.state != LaneState.DONE) {
                    done = null
                } else if (event.kind == TaskEventKind.CREATED ||
                    (event.kind == TaskEventKind.MOVED && event.from?.state != LaneState.DONE)
                ) {
                    done = event.at
                }
            }
            return done
        }
    }
}
