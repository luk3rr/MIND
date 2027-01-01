/*
 * Filename: TimeEngine.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.time

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.PausedReason
import com.luk3rr.mind.core.contract.TimeMode
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.NewSession
import com.luk3rr.mind.core.store.SessionWriter
import kotlin.math.max
import kotlin.math.min

/** An automatic session left paused this long is over; the next activity starts a new one. */
internal const val SESSION_GAP_MS = 10 * 60_000L

/** How often the open interval is saved while the timer runs. */
internal const val FLUSH_MS = 30_000L

/** No tick for this long while the app was ticking: the computer slept or the app was frozen. */
internal const val STALL_MS = 60_000L

/** The shortest and the longest stretch that is offered back after the idle limit. */
internal const val MIN_OFFER_MS = 60_000L
internal const val MAX_OFFER_MS = 60 * 60_000L

private const val MS_PER_SECOND = 1_000L

/** How long the automatic counting goes on without any sign of the person, by what they are doing. */
internal data class TimeLimits(val studySeconds: Int, val readingSeconds: Int) {
    fun millisOf(source: TimeSource): Long =
        (if (source == TimeSource.READING) readingSeconds else studySeconds) * MS_PER_SECOND
}

/** What an interval is about. */
internal data class TimeTarget(
    val source: TimeSource,
    val topicId: Int? = null,
    val materialId: Int? = null,
    val bookUid: String? = null,
)

/** A stretch after the idle limit that was not counted, which the person may ask to count. */
internal data class MissedStretch(val from: Long, val millis: Long, val target: TimeTarget)

/** The interval that is being counted now: its row in the database and when it started. */
internal class OpenInterval(val id: Long, val startedAt: Long, val day: String, val source: TimeSource)

/**
 * The state machine of the study timer: a manual timer
 * and an automatic counting driven by study activity, pauses by hand, by lost focus, by leaving the screen and by
 * idleness, and sessions saved as intervals. It knows nothing about screens or timers: the clock and the time zone are
 * injected, and the rows are written through the [SessionWriter] each call receives, so a call is one transaction.
 *
 * The automatic counting runs for at most the idle limit after the last sign of the person. What goes by after that is
 * offered back ([missed]) when they return. Every operation applies the limit before it writes anything.
 */
// One function per operation of the timer, plus the small steps they share.
@Suppress("TooManyFunctions")
internal class TimeEngine(private val clock: Clock, private val tz: TzOffset) {
    var status = TimeStatus.IDLE
        private set
    var mode: TimeMode? = null
        private set
    var pausedReason: PausedReason? = null
        private set
    var open: OpenInterval? = null
        private set
    var topicId: Int? = null
        private set
    var materialId: Int? = null
        private set
    var bookUid: String? = null
        private set
    var lastSource: TimeSource? = null
        private set

    /** Seconds of the intervals of the current session that are already closed. */
    var closedSeconds = 0
        private set

    /** The stretches after the idle limit that the person has not answered about. */
    var missed: List<MissedStretch> = emptyList()
        private set
    private var lastActivity: Long? = null
    private var pausedAt: Long? = null
    private var lastFlushAt: Long? = null
    private var lastTickAt: Long? = null

    /** The idle pause the person has not come back from: where the counting stopped, and of what. */
    private var awaiting: MissedStretch? = null

    /** Set by every change the screens must hear about; [takeChanged] reads and clears it. */
    private var changed = false

    fun takeChanged(): Boolean = changed.also { changed = false }

    /** Tells the screens something changed that the engine does not know about (a setting, a deleted interval). */
    fun touch() {
        changed = true
    }

    /** Starts the manual timer, optionally on a topic; with a session already active it changes nothing. */
    fun start(writer: SessionWriter, topic: Int?, limits: TimeLimits) {
        expire(writer, limits)
        if (status != TimeStatus.IDLE) return
        comeBack()
        beginSession(TimeSource.MANUAL, topic, null)
        mode = TimeMode.MANUAL
        openInterval(writer, TimeSource.MANUAL)
        changed = true
    }

    /** Pauses the open interval; an automatic session pauses as if the window lost focus. */
    fun pause(writer: SessionWriter, limits: TimeLimits) {
        expire(writer, limits)
        if (status != TimeStatus.RUNNING) return
        suspendAs(writer, if (mode == TimeMode.AUTO) PausedReason.BLUR else PausedReason.MANUAL)
    }

    fun resume(writer: SessionWriter, limits: TimeLimits) {
        expire(writer, limits)
        if (status != TimeStatus.PAUSED) return
        comeBack()
        status = TimeStatus.RUNNING
        pausedReason = null
        pausedAt = null
        lastActivity = clock()
        openInterval(writer, if (mode == TimeMode.MANUAL) TimeSource.MANUAL else lastSource ?: TimeSource.CARDS)
        changed = true
    }

    /** Ends the session: the open interval is closed and the timer goes back to idle. */
    fun stop(writer: SessionWriter, limits: TimeLimits) {
        expire(writer, limits)
        if (status == TimeStatus.IDLE) return
        closeInterval(writer)
        reset()
        changed = true
    }

    /**
     * A sign of the person on a study screen. It opens an automatic interval, keeps it alive, or moves it to another
     * source, topic or material. While the manual timer runs it is absorbed (counted once), and while it is paused by
     * hand nothing is counted.
     */
    fun activity(writer: SessionWriter, target: TimeTarget, limits: TimeLimits) {
        val now = clock()
        expire(writer, limits)
        if (mode == TimeMode.MANUAL) {
            if (status == TimeStatus.RUNNING) lastActivity = now
            return
        }
        comeBack()
        val same = status == TimeStatus.RUNNING && open?.source == target.source &&
            topicId == target.topicId && materialId == target.materialId && bookUid == target.bookUid
        lastActivity = now
        if (same) return
        if (status == TimeStatus.RUNNING) closeInterval(writer)
        if (status == TimeStatus.IDLE) beginSession(target.source, target.topicId, target.materialId)
        topicId = target.topicId
        materialId = target.materialId
        bookUid = target.bookUid
        mode = TimeMode.AUTO
        status = TimeStatus.RUNNING
        pausedReason = null
        pausedAt = null
        openInterval(writer, target.source)
        changed = true
    }

    /** The person left the screen where the [target] (the source, and what was being read) was being counted. */
    fun leave(writer: SessionWriter, target: TimeTarget, limits: TimeLimits) {
        expire(writer, limits)
        val waiting = awaiting
        if (waiting != null && waiting.target.isSamePlace(target)) comeBack()
        if (mode != TimeMode.AUTO || status != TimeStatus.RUNNING) return
        if (open?.source != target.source || materialId != target.materialId || bookUid != target.bookUid) return
        suspendAs(writer, PausedReason.LEFT)
    }

    /** The window lost focus: the automatic counting pauses until the next interaction. */
    fun blur(writer: SessionWriter, limits: TimeLimits) {
        expire(writer, limits)
        if (mode != TimeMode.AUTO) {
            flush(writer)
            return
        }
        if (status == TimeStatus.RUNNING) suspendAs(writer, PausedReason.BLUR)
    }

    /** The person went to study elsewhere: whatever is running here stops, so that time is counted only once. */
    fun yield(writer: SessionWriter, limits: TimeLimits) {
        expire(writer, limits)
        if (status == TimeStatus.RUNNING) suspendAs(writer, PausedReason.LEFT)
    }

    /** Closes everything before the workspace or the app goes away. */
    fun shutdown(writer: SessionWriter, limits: TimeLimits) {
        expire(writer, limits)
        if (status == TimeStatus.IDLE) return
        closeInterval(writer)
        reset()
    }

    /** Looks for idleness and writes the open interval when it is time; the app calls it every few seconds. */
    fun tick(writer: SessionWriter, limits: TimeLimits) {
        val now = clock()
        expire(writer, limits)
        lastTickAt = now
        val last = lastFlushAt
        if (open != null && (last == null || now - last >= FLUSH_MS)) flush(writer)
    }

    /** Applies the limit and writes the open interval as it is now. */
    fun save(writer: SessionWriter, limits: TimeLimits) {
        expire(writer, limits)
        flush(writer)
    }

    /** Applies the idle limit, the sleep of the computer and the end of a long-paused automatic session. */
    fun expire(writer: SessionWriter, limits: TimeLimits) {
        val now = clock()
        val slept = lastTickAt?.takeIf { now - it > STALL_MS }
        if (slept != null) lastTickAt = now
        if (mode != TimeMode.AUTO) return
        val active = lastActivity
        val paused = pausedAt
        val current = open
        if (status == TimeStatus.RUNNING && active != null && current != null) {
            val limit = active + limits.millisOf(current.source)
            // A sleeping computer was not being read on, whatever the limit says; nothing of it is offered back.
            val awake = slept?.let { max(it, active) }
            val idle = now > limit
            if (!idle && awake == null) return
            val end = min(limit, awake ?: limit)
            val target = TimeTarget(current.source, topicId, materialId, bookUid)
            closeInterval(writer, end)
            status = TimeStatus.PAUSED
            pausedReason = PausedReason.IDLE
            pausedAt = end
            awaiting = if (awake == null) MissedStretch(end, 0, target) else null
            changed = true
        } else if (status == TimeStatus.PAUSED && paused != null && now - paused > SESSION_GAP_MS) {
            reset()
            changed = true
        }
    }

    /** Counts the stretches the person said they were studying. */
    fun acceptMissed(writer: SessionWriter) {
        missed.forEach { stretch ->
            val seconds = (stretch.millis / MS_PER_SECOND).toInt()
            writer.insertSession(
                NewSession(
                    Iso.format(stretch.from),
                    Iso.format(stretch.from + stretch.millis),
                    seconds,
                    stretch.target.source.wire(),
                    StudyDay.of(stretch.from, tz),
                    stretch.target.materialId,
                    stretch.target.topicId,
                    stretch.target.bookUid,
                ),
            )
        }
        dismissMissed()
    }

    fun dismissMissed() {
        if (missed.isEmpty()) return
        missed = emptyList()
        changed = true
    }

    /** The person is back after an idle pause: what went by since the counting stopped is offered to them. */
    private fun comeBack() {
        val waiting = awaiting ?: return
        awaiting = null
        val gone = clock() - waiting.from
        if (gone < MIN_OFFER_MS || gone > MAX_OFFER_MS) return
        missed = missed + waiting.copy(millis = gone)
        changed = true
    }

    private fun suspendAs(writer: SessionWriter, reason: PausedReason) {
        closeInterval(writer)
        status = TimeStatus.PAUSED
        pausedReason = reason
        pausedAt = clock()
        changed = true
    }

    private fun flush(writer: SessionWriter) {
        val current = open ?: return
        val now = clock()
        lastFlushAt = now
        if (StudyDay.of(now, tz) != current.day) {
            closeInterval(writer)
            openInterval(writer, current.source)
            return
        }
        writeOpen(writer, now)
    }

    private fun beginSession(source: TimeSource, topic: Int?, material: Int?) {
        topicId = topic
        materialId = material
        bookUid = null
        closedSeconds = 0
        lastSource = source
        status = TimeStatus.RUNNING
        pausedReason = null
        pausedAt = null
        lastActivity = clock()
    }

    private fun reset() {
        status = TimeStatus.IDLE
        mode = null
        pausedReason = null
        pausedAt = null
        lastActivity = null
        closedSeconds = 0
        topicId = null
        materialId = null
        bookUid = null
        lastSource = null
    }

    private fun openInterval(writer: SessionWriter, source: TimeSource) {
        val now = clock()
        val day = StudyDay.of(now, tz)
        val iso = Iso.format(now)
        val id =
            writer.insertSession(NewSession(iso, iso, 0, source.wire(), day, materialId, topicId, bookUid))
        open = OpenInterval(id, now, day, source)
        lastSource = source
        lastFlushAt = now
    }

    private fun writeOpen(writer: SessionWriter, at: Long): Int {
        val current = open ?: return 0
        val seconds = max(0L, (at - current.startedAt + MS_PER_SECOND / 2).floorDiv(MS_PER_SECOND)).toInt()
        writer.updateSession(current.id, Iso.format(at), seconds)
        return seconds
    }

    private fun closeInterval(writer: SessionWriter, at: Long = clock()) {
        if (open == null) return
        closedSeconds += writeOpen(writer, at)
        open = null
    }
}

private fun TimeTarget.isSamePlace(other: TimeTarget) =
    source == other.source && materialId == other.materialId && bookUid == other.bookUid

/** The name of a source in the database and in the contract. */
internal fun TimeSource.wire(): String = name.lowercase()
