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
import com.luk3rr.mind.core.store.WorkspaceWriter
import kotlin.math.max

/** An automatic session left paused this long is over; the next activity starts a new one. */
internal const val SESSION_GAP_MS = 10 * 60_000L

/** How often the open interval is saved while the timer runs. */
internal const val FLUSH_MS = 30_000L

private const val MS_PER_SECOND = 1_000L

/** The interval that is being counted now: its row in the database and when it started. */
internal class OpenInterval(val id: Long, val startedAt: Long, val day: String, val source: TimeSource)

/**
 * The state machine of the study timer, with the rules of the `TimeService` of the TypeScript core: a manual timer
 * and an automatic counting driven by study activity, pauses by hand, by lost focus and by idleness, and sessions
 * saved as intervals. It knows nothing about screens or timers: the clock and the time zone are injected, and the
 * rows are written through the [WorkspaceWriter] each call receives, so a call is one transaction.
 */
// One function per operation of the TypeScript `TimeService` it mirrors, plus the small steps they share.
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
    var lastSource: TimeSource? = null
        private set

    /** Seconds of the intervals of the current session that are already closed. */
    var closedSeconds = 0
        private set
    private var lastActivity: Long? = null
    private var pausedAt: Long? = null
    private var lastFlushAt: Long? = null

    /** Set by every change the screens must hear about; [takeChanged] reads and clears it. */
    private var changed = false

    fun takeChanged(): Boolean = changed.also { changed = false }

    /** Tells the screens something changed that the engine does not know about (a setting, a deleted interval). */
    fun touch() {
        changed = true
    }

    /** Starts the manual timer, optionally on a topic; with a session already active it changes nothing. */
    fun start(writer: WorkspaceWriter, topic: Int?, idleSeconds: Int) {
        expire(writer, idleSeconds)
        if (status != TimeStatus.IDLE) return
        beginSession(TimeSource.MANUAL, topic, null)
        mode = TimeMode.MANUAL
        openInterval(writer, TimeSource.MANUAL)
        changed = true
    }

    /** Pauses the open interval; an automatic session pauses as if the window lost focus. */
    fun pause(writer: WorkspaceWriter) {
        if (status != TimeStatus.RUNNING) return
        closeInterval(writer)
        status = TimeStatus.PAUSED
        pausedReason = if (mode == TimeMode.AUTO) PausedReason.BLUR else PausedReason.MANUAL
        pausedAt = clock()
        changed = true
    }

    fun resume(writer: WorkspaceWriter) {
        if (status != TimeStatus.PAUSED) return
        status = TimeStatus.RUNNING
        pausedReason = null
        pausedAt = null
        lastActivity = clock()
        openInterval(writer, if (mode == TimeMode.MANUAL) TimeSource.MANUAL else lastSource ?: TimeSource.CARDS)
        changed = true
    }

    /** Ends the session: the open interval is closed and the timer goes back to idle. */
    fun stop(writer: WorkspaceWriter) {
        if (status == TimeStatus.IDLE) return
        closeInterval(writer)
        reset()
        changed = true
    }

    /**
     * An interaction on a study screen. It opens an automatic interval, keeps it alive, or moves it to another source,
     * topic or material. While the manual timer runs it is absorbed (counted once), and while it is paused by hand
     * nothing is counted.
     */
    fun activity(writer: WorkspaceWriter, source: TimeSource, topic: Int?, material: Int?, idleSeconds: Int) {
        val now = clock()
        expire(writer, idleSeconds)
        if (mode == TimeMode.MANUAL) {
            if (status == TimeStatus.RUNNING) lastActivity = now
            return
        }
        val same =
            status == TimeStatus.RUNNING && open?.source == source && topicId == topic && materialId == material
        lastActivity = now
        if (same) return
        if (status == TimeStatus.RUNNING) closeInterval(writer)
        if (status == TimeStatus.IDLE) beginSession(source, topic, material)
        topicId = topic
        materialId = material
        mode = TimeMode.AUTO
        status = TimeStatus.RUNNING
        pausedReason = null
        pausedAt = null
        openInterval(writer, source)
        changed = true
    }

    /** The window lost focus: the automatic counting pauses until the next interaction. */
    fun blur(writer: WorkspaceWriter, idleSeconds: Int) {
        val now = clock()
        expire(writer, idleSeconds)
        if (mode != TimeMode.AUTO || status != TimeStatus.RUNNING) return
        closeInterval(writer)
        status = TimeStatus.PAUSED
        pausedReason = PausedReason.BLUR
        pausedAt = now
        changed = true
    }

    /** Closes everything before the workspace or the app goes away. */
    fun shutdown(writer: WorkspaceWriter) {
        if (status == TimeStatus.IDLE) return
        closeInterval(writer, endOfActivity(clock()))
        reset()
    }

    /** Looks for idleness and writes the open interval when it is time; the app calls it every few seconds. */
    fun tick(writer: WorkspaceWriter, idleSeconds: Int) {
        val now = clock()
        expire(writer, idleSeconds)
        val last = lastFlushAt
        if (open != null && (last == null || now - last >= FLUSH_MS)) flush(writer)
    }

    /** Writes the open interval, splitting it when the study day turned over. */
    fun flush(writer: WorkspaceWriter) {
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

    /** Applies the idle limit and the end of a long-paused automatic session. */
    fun expire(writer: WorkspaceWriter, idleSeconds: Int) {
        if (mode != TimeMode.AUTO) return
        val now = clock()
        val active = lastActivity
        val paused = pausedAt
        if (status == TimeStatus.RUNNING && active != null) {
            if (now - active > idleSeconds * MS_PER_SECOND) {
                closeInterval(writer, active)
                status = TimeStatus.PAUSED
                pausedReason = PausedReason.IDLE
                pausedAt = active
                changed = true
            }
        } else if (status == TimeStatus.PAUSED && paused != null && now - paused > SESSION_GAP_MS) {
            reset()
            changed = true
        }
    }

    /** The end of an automatic interval is its last interaction; a manual one runs to [now]. */
    private fun endOfActivity(now: Long): Long {
        val last = lastActivity
        return if (mode == TimeMode.AUTO && last != null && last < now) last else now
    }

    private fun beginSession(source: TimeSource, topic: Int?, material: Int?) {
        topicId = topic
        materialId = material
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
        lastSource = null
    }

    private fun openInterval(writer: WorkspaceWriter, source: TimeSource) {
        val now = clock()
        val day = StudyDay.of(now, tz)
        val iso = Iso.format(now)
        val id =
            writer.insertSession(NewSession(iso, iso, 0, source.wire(), day, materialId, topicId))
        open = OpenInterval(id, now, day, source)
        lastSource = source
        lastFlushAt = now
    }

    private fun writeOpen(writer: WorkspaceWriter, at: Long): Int {
        val current = open ?: return 0
        val seconds = max(0L, (at - current.startedAt + MS_PER_SECOND / 2).floorDiv(MS_PER_SECOND)).toInt()
        writer.updateSession(current.id, Iso.format(at), seconds)
        return seconds
    }

    private fun closeInterval(writer: WorkspaceWriter, at: Long = clock()) {
        if (open == null) return
        closedSeconds += writeOpen(writer, at)
        open = null
    }
}

/** The name of a source in the database and in the contract. */
internal fun TimeSource.wire(): String = name.lowercase()
