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
import com.luk3rr.mind.core.contract.TimeEditSessionInput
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
    /** Whether there are intervals older than the ones of [sessions]. */
    val moreSessions: Boolean = false,
)

sealed interface TimeScreenState {
    data object Loading : TimeScreenState

    data class Failed(val message: String) : TimeScreenState

    data class Ready(val data: TimeData) : TimeScreenState
}

private const val SESSIONS_PAGE = 20
private const val LARGEST_READ = 200
private const val WEEK = 7
private const val SECONDS_PER_MINUTE = 60

/** The Time screen: the timer, today's time by source, the intervals and the settings. */
@Suppress("TooManyFunctions") // one function per thing the person does on the screen
class TimeModel(private val core: CoreApi, private val workspaceId: Int, private val nowMs: () -> Long) {
    var state: TimeScreenState by mutableStateOf(TimeScreenState.Loading)
        private set

    /** The reason the last action was refused, shown on the screen until the next one. */
    var problem: String? by mutableStateOf(null)
        private set
    private val workspace = WorkspaceOnlyInput(workspaceId)

    /** How many intervals the screen shows, which grows as the person asks for older ones. */
    private var shown = SESSIONS_PAGE

    suspend fun load() {
        val timer = core.time.state(workspace)
        if (timer is Result.Fail) {
            state = TimeScreenState.Failed(timer.error.message)
            return
        }
        // One more than is shown, to know whether there are older ones.
        val sessions = read(shown + 1)
        val week = (core.timeReport.stats(TimeStatsInput(workspaceId, WEEK)) as? Result.Ok)?.data
        val settings = (core.timeReport.settings(workspace) as? Result.Ok)?.data
        val topics = (core.study.today(StudyTodayInput(workspaceId)) as? Result.Ok)?.data?.facets?.topics.orEmpty()
        state =
            if (sessions == null || week == null || settings == null) {
                TimeScreenState.Failed("Não foi possível ler o tempo de estudo.")
            } else {
                TimeScreenState.Ready(
                    TimeData(
                        (timer as Result.Ok).data,
                        nowMs(),
                        sessions.take(shown),
                        week,
                        settings,
                        topics,
                        sessions.size > shown,
                    ),
                )
            }
    }

    /** The newest [count] intervals, read in as many calls as it takes; `null` when they cannot be read. */
    private suspend fun read(count: Int): List<SessionInfo>? {
        val read = mutableListOf<SessionInfo>()
        do {
            val size = minOf(LARGEST_READ, count - read.size)
            val input = TimeSessionsInput(workspaceId, size, read.size)
            val page = (core.timeReport.sessions(input) as? Result.Ok)?.data?.sessions ?: return null
            read += page
        } while (page.size == size && read.size < count)
        return read
    }

    suspend fun showMore() {
        shown += SESSIONS_PAGE
        load()
    }

    /** Corrects how long an interval lasted. */
    suspend fun editSession(session: SessionInfo, seconds: Int) = act {
        val input = TimeEditSessionInput(workspaceId, session.id, seconds, session.bookUid != null)
        core.timeReport.editSession(input)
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
