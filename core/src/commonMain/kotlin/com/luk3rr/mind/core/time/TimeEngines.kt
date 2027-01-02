/*
 * Filename: TimeEngines.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.time

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SecondsBySource
import com.luk3rr.mind.core.contract.TimeMode
import com.luk3rr.mind.core.contract.TimeSettings
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.SessionWriter
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlin.math.floor
import kotlin.math.max

private const val MS_PER_SECOND = 1_000.0
private const val EVENT_BUFFER = 16
private const val HALF = 0.5

/**
 * The timers of the open workspaces, one engine each, and what the two time APIs share: running a use case with the
 * engine of a workspace, building the state the screens show, and telling them when it changed.
 */
// Running, coordinating and showing the timers of the workspaces and the one of the books.
@Suppress("TooManyFunctions")
internal class TimeEngines(
    private val stores: OpenWorkspaces,
    val clock: Clock,
    val tz: TzOffset,
    val books: BookTime,
) {
    private val engines = mutableMapOf<Int, TimeEngine>()
    private val events =
        MutableSharedFlow<TimeState>(extraBufferCapacity = EVENT_BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** The state after every change (`time:changed`). */
    val changes: SharedFlow<TimeState> = events

    fun engine(workspaceId: Int): TimeEngine = engines.getOrPut(workspaceId) { TimeEngine(clock, tz) }

    /** The workspaces that have a timer. */
    val ids: List<Int> get() = engines.keys.toList()

    /** Whether the person is on a book, so that its timer is the one the screens show. */
    var onBook = false

    /** The timer of the books while it is the one in use; `null` while it is a workspace's turn. */
    val bookInUse: TimeEngine? get() = books.engine.takeIf { onBook && it.status != TimeStatus.IDLE }

    /** Whether the person started a timer by hand that is counting, so that nothing else is counted. */
    val manualRunning: Boolean
        get() = engines.values.any { it.mode == TimeMode.MANUAL && it.status == TimeStatus.RUNNING }

    /**
     * Runs one step of the timer of the books. While there is nothing of it to change the catalog is not touched,
     * unless the step [starts] it.
     */
    suspend fun onBooks(starts: Boolean = false, step: (SessionWriter, TimeEngine, TimeLimits) -> Unit): Result<Unit> {
        val engine = books.engine
        if (!starts && engine.status == TimeStatus.IDLE && engine.missed.isEmpty()) return Result.Ok(Unit)
        val limits = bookLimits()
        val result = books.change { step(it, engine, limits) }
        if (engine.takeChanged()) events.tryEmit(bookState())
        return result
    }

    /** The limits of reading a book, which do not depend on a workspace. */
    private suspend fun bookLimits(): TimeLimits = TimeSettingsRules.read(emptyMap(), appValues()).limits

    /** Runs a use case with the engine and the settings of a workspace, then tells the screens if something changed. */
    suspend fun <T> run(
        workspaceId: Int,
        block: suspend (WritableWorkspaceStore, TimeEngine, TimeSettings) -> Result<T>,
    ): Result<T> = stores.writing(workspaceId) { store ->
        val engine = engine(workspaceId)
        val settings = TimeSettingsRules.read(store.meta(), appValues())
        val result = block(store, engine, settings)
        if (engine.takeChanged()) events.tryEmit(stateOf(store, engine, settings))
        result
    }

    /** The settings of this device, from `app.db`. */
    suspend fun appValues(): Map<String, String> = stores.appStore().settingValues()

    /** Stops the timers of every other workspace, all of them for `null`: one thing is studied at a time. */
    suspend fun yieldAllBut(workspaceId: Int?) {
        ids.filter { it != workspaceId }.forEach { other ->
            run(other) { store, engine, settings ->
                store.write { engine.yield(this, settings.limits) }
                Result.Ok(Unit)
            }
        }
    }

    /** What the screen shows: the timer in use, plus the time of today (stored, and the open intervals as of now). */
    suspend fun stateOf(store: WorkspaceStore, engine: TimeEngine, settings: TimeSettings): TimeState {
        val today = StudyDay.of(clock(), tz)
        val stored = store.daySeconds(today, engine.open?.id)
        val seconds = TimeSource.entries.associateWith { stored[it.wire()] ?: 0 }.toMutableMap()
        addLive(seconds, engine, today)
        addBooks(seconds, today)
        return state(bookInUse ?: engine, seconds, settings.dailyGoalMin, engine.missed + books.engine.missed)
    }

    /** Seconds of reading of a material today: what is stored plus the interval being counted now. */
    suspend fun materialSeconds(store: WorkspaceStore, engine: TimeEngine, materialId: Int): Int {
        val today = StudyDay.of(clock(), tz)
        val stored = store.materialSeconds(today, materialId, engine.open?.id)
        return stored + liveReading(engine, today) { engine.materialId == materialId }
    }

    /** Seconds of reading of a book today. */
    suspend fun bookSeconds(bookUid: String): Int {
        val today = StudyDay.of(clock(), tz)
        val engine = books.engine
        val openId = engine.open?.id
        val stored = books.sessions(today)
            .filter { it.bookUid == bookUid && it.day == today && it.id != openId }
            .sumOf { it.seconds }
        return stored + liveReading(engine, today) { engine.bookUid == bookUid }
    }

    private fun liveReading(engine: TimeEngine, today: String, ofDocument: () -> Boolean): Int {
        val open = engine.open?.takeIf { it.day == today && it.source == TimeSource.READING } ?: return 0
        return if (ofDocument()) floor(liveSeconds(engine) + HALF).toInt() else 0
    }

    /** What the reader of a book shows when there is no workspace around: only the time of the books. */
    suspend fun bookState(): TimeState {
        val seconds = TimeSource.entries.associateWith { 0 }.toMutableMap()
        addBooks(seconds, StudyDay.of(clock(), tz))
        return state(books.engine, seconds, 0, books.engine.missed)
    }

    private suspend fun addBooks(seconds: MutableMap<TimeSource, Int>, today: String) {
        val openId = books.engine.open?.id
        val stored = books.sessions(today).filter { it.day == today && it.id != openId }.sumOf { it.seconds }
        seconds[TimeSource.READING] = seconds.getValue(TimeSource.READING) + stored
        addLive(seconds, books.engine, today)
    }

    private fun addLive(seconds: MutableMap<TimeSource, Int>, engine: TimeEngine, today: String) {
        val open = engine.open?.takeIf { it.day == today } ?: return
        seconds[open.source] = seconds.getValue(open.source) + floor(liveSeconds(engine) + HALF).toInt()
    }

    private fun liveSeconds(engine: TimeEngine): Double =
        engine.open?.let { max(0.0, (clock() - it.startedAt) / MS_PER_SECOND) } ?: 0.0

    private fun state(
        shown: TimeEngine,
        seconds: Map<TimeSource, Int>,
        goalMinutes: Int,
        missed: List<MissedStretch>,
    ) = TimeState(
        status = shown.status,
        mode = shown.mode,
        source = shown.open?.source ?: shown.lastSource,
        pausedReason = shown.pausedReason,
        startedAt = shown.open?.let { Iso.format(it.startedAt) },
        activeSeconds = floor(shown.closedSeconds + liveSeconds(shown)).toInt(),
        topicId = shown.topicId,
        materialId = shown.materialId,
        todaySeconds = seconds.values.sum(),
        missedSeconds = (missed.sumOf { it.millis } / MS_PER_SECOND).toInt().takeIf { it > 0 },
        goalMinutes = goalMinutes,
        bySource =
        SecondsBySource(
            seconds.getValue(TimeSource.CARDS),
            seconds.getValue(TimeSource.PRACTICE),
            seconds.getValue(TimeSource.READING),
            seconds.getValue(TimeSource.MANUAL),
        ),
    )

    /** The timer of a workspace that no longer exists is forgotten, without saving anything. */
    fun forget(workspaceId: Int) {
        engines.remove(workspaceId)
    }

    /** The timer of a workspace is closed and forgotten (the app is going away, or the workspace was closed). */
    suspend fun shutdown(workspaceId: Int): Result<Unit> = stores.writing(workspaceId) { store ->
        val limits = TimeSettingsRules.read(store.meta(), appValues()).limits
        engines.remove(workspaceId)?.let { engine -> store.write { engine.shutdown(this, limits) } }
        Result.Ok(Unit)
    }
}
