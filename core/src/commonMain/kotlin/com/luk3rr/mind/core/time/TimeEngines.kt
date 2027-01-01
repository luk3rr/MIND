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
import com.luk3rr.mind.core.contract.TimeSettings
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.fsrs.Iso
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
internal class TimeEngines(private val stores: OpenWorkspaces, val clock: Clock, val tz: TzOffset) {
    private val engines = mutableMapOf<Int, TimeEngine>()
    private val events =
        MutableSharedFlow<TimeState>(extraBufferCapacity = EVENT_BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** The state after every change (`time:changed`). */
    val changes: SharedFlow<TimeState> = events

    fun engine(workspaceId: Int): TimeEngine = engines.getOrPut(workspaceId) { TimeEngine(clock, tz) }

    /** The workspaces that have a timer. */
    val ids: List<Int> get() = engines.keys.toList()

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

    /** Stops every other timer: the person studies one thing at a time. */
    suspend fun yieldAllBut(workspaceId: Int) {
        ids.filter { it != workspaceId }.forEach { other ->
            run(other) { store, engine, settings ->
                store.write { engine.yield(this, settings.limits) }
                Result.Ok(Unit)
            }
        }
    }

    /** What the screen shows: the timer, plus the time of today (stored, and the open interval as it is now). */
    suspend fun stateOf(store: WorkspaceStore, engine: TimeEngine, settings: TimeSettings): TimeState {
        val now = clock()
        val today = StudyDay.of(now, tz)
        val open = engine.open
        val live = open?.let { max(0.0, (now - it.startedAt) / MS_PER_SECOND) } ?: 0.0
        val stored = store.daySeconds(today, open?.id)
        val seconds = TimeSource.entries.associateWith { stored[it.wire()] ?: 0 }.toMutableMap()
        if (open != null && open.day == today) {
            seconds[open.source] = seconds.getValue(open.source) + floor(live + HALF).toInt()
        }
        return TimeState(
            status = engine.status,
            mode = engine.mode,
            source = open?.source ?: engine.lastSource,
            pausedReason = engine.pausedReason,
            startedAt = open?.let { Iso.format(it.startedAt) },
            activeSeconds = floor(engine.closedSeconds + live).toInt(),
            topicId = engine.topicId,
            materialId = engine.materialId,
            todaySeconds = seconds.values.sum(),
            missedSeconds = (engine.missed.sumOf { it.millis } / MS_PER_SECOND).toInt().takeIf { it > 0 },
            goalMinutes = settings.dailyGoalMin,
            bySource =
            SecondsBySource(
                seconds.getValue(TimeSource.CARDS),
                seconds.getValue(TimeSource.PRACTICE),
                seconds.getValue(TimeSource.READING),
                seconds.getValue(TimeSource.MANUAL),
            ),
        )
    }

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
