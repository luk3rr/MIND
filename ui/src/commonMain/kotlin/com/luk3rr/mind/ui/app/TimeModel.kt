/*
 * Filename: TimeModel.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SessionInfo
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.TimeDeleteSessionInput
import com.luk3rr.mind.core.contract.TimeSaveSettingsInput
import com.luk3rr.mind.core.contract.TimeSessionsInput
import com.luk3rr.mind.core.contract.TimeSettings
import com.luk3rr.mind.core.contract.TimeStartInput
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStats
import com.luk3rr.mind.core.contract.TimeStatsInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

/** Everything the Time screen shows; [fetchedAt] lets the screen keep the clock moving between two reads. */
data class TimeData(
    val state: TimeState,
    val fetchedAt: Long,
    val sessions: List<SessionInfo>,
    val week: TimeStats,
    val settings: TimeSettings,
    val topics: List<Facet>,
)

sealed interface TimeScreenState {
    data object Loading : TimeScreenState

    data class Failed(val message: String) : TimeScreenState

    data class Ready(val data: TimeData) : TimeScreenState
}

private const val RECENT_SESSIONS = 20
private const val WEEK = 7
private const val SECONDS_PER_MINUTE = 60

/** The Time screen: the timer, today's time by source, the latest intervals and the settings. */
class TimeModel(private val core: CoreApi, private val workspaceId: Int, private val nowMs: () -> Long) {
    var state: TimeScreenState by mutableStateOf(TimeScreenState.Loading)
        private set

    /** The reason the last action was refused, shown on the screen until the next one. */
    var problem: String? by mutableStateOf(null)
        private set
    private val workspace = WorkspaceOnlyInput(workspaceId)

    suspend fun load() {
        val timer = core.time.state(workspace)
        if (timer is Result.Fail) {
            state = TimeScreenState.Failed(timer.error.message)
            return
        }
        val sessions = (core.timeReport.sessions(TimeSessionsInput(workspaceId, RECENT_SESSIONS)) as? Result.Ok)?.data
        val week = (core.timeReport.stats(TimeStatsInput(workspaceId, WEEK)) as? Result.Ok)?.data
        val settings = (core.timeReport.settings(workspace) as? Result.Ok)?.data
        val topics = (core.study.today(StudyTodayInput(workspaceId)) as? Result.Ok)?.data?.facets?.topics.orEmpty()
        state =
            if (sessions == null || week == null || settings == null) {
                TimeScreenState.Failed("Não foi possível ler o tempo de estudo.")
            } else {
                TimeScreenState.Ready(
                    TimeData((timer as Result.Ok).data, nowMs(), sessions.sessions, week, settings, topics),
                )
            }
    }

    suspend fun start(topicId: Int?) = act { core.time.start(TimeStartInput(workspaceId, topicId)) }

    suspend fun pause() = act { core.time.pause(workspace) }

    suspend fun resume() = act { core.time.resume(workspace) }

    suspend fun stop() = act { core.time.stop(workspace) }

    suspend fun answerMissed(count: Boolean) =
        act { if (count) core.time.acceptMissed(workspace) else core.time.dismissMissed(workspace) }

    suspend fun deleteSession(session: SessionInfo) = act {
        core.timeReport.deleteSession(TimeDeleteSessionInput(workspaceId, session.id, session.bookUid != null))
    }

    /** Saves the settings; the message names what is wrong, `null` when all was saved. */
    suspend fun saveSettings(goal: Int?, idle: Int?, readingMinutes: Int?, automatic: Boolean): String? {
        val reading = readingMinutes?.let { it * SECONDS_PER_MINUTE }
        val input = TimeSaveSettingsInput(workspaceId, goal, idle, automatic, reading)
        return when (val result = core.timeReport.saveSettings(input)) {
            is Result.Ok -> null.also { load() }
            is Result.Fail -> result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
        }
    }

    private suspend fun <T> act(action: suspend () -> Result<T>) {
        problem = (action() as? Result.Fail)?.error?.message
        load()
    }
}
