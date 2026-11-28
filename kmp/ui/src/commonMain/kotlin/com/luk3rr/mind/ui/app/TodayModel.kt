/*
 * Filename: TodayModel.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyCounts
import com.luk3rr.mind.core.contract.StudySettingsInfo
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.TodaySummary
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

/** Everything the Today screen shows. */
data class TodayData(
    val counts: StudyCounts,
    val settings: StudySettingsInfo,
    val library: TodaySummary,
    /** Seconds studied today and the goal in minutes; `null` when the timer cannot be read (a read-only folder). */
    val timeSeconds: Int?,
    val goalMinutes: Int?,
)

sealed interface TodayState {
    data object Loading : TodayState

    /** The library has no cards at all. */
    data object Empty : TodayState

    data class Ready(val data: TodayData) : TodayState

    data class Failed(val message: String) : TodayState
}

/** The Today screen: what is due, what is new, what was done and the goals. */
class TodayModel(private val core: CoreApi, private val workspaceId: Int) {
    var state: TodayState by mutableStateOf(TodayState.Loading)
        private set

    suspend fun load() {
        val today = core.study.today(StudyTodayInput(workspaceId))
        val summary = core.study.summary(WorkspaceOnlyInput(workspaceId))
        if (today is Result.Fail) {
            state = TodayState.Failed(today.error.message)
            return
        }
        if (summary is Result.Fail) {
            state = TodayState.Failed(summary.error.message)
            return
        }
        val library = (summary as Result.Ok).data
        val data = (today as Result.Ok).data
        val time = (core.time.state(WorkspaceOnlyInput(workspaceId)) as? Result.Ok)?.data
        state =
            if (library.cards == 0) {
                TodayState.Empty
            } else {
                TodayState.Ready(
                    TodayData(data.counts, data.settings, library, time?.todaySeconds, time?.goalMinutes),
                )
            }
    }
}
