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
import com.luk3rr.mind.core.contract.PracticeCountsInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyCounts
import com.luk3rr.mind.core.contract.StudySettingsInfo
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.TodayStudy
import com.luk3rr.mind.core.contract.TodaySummary
import com.luk3rr.mind.core.contract.TopicStat
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

/** Everything the Today screen shows. */
data class TodayData(
    val counts: StudyCounts,
    val settings: StudySettingsInfo,
    val library: TodaySummary,
    /** Seconds studied today and the goal in minutes; `null` when the timer cannot be read (a read-only folder). */
    val timeSeconds: Int?,
    val goalMinutes: Int?,
    /** The topics that need work, worst first. */
    val weakest: List<TopicStat> = emptyList(),
    /** Questions waiting to be practiced. */
    val toPractice: Int = 0,
)

sealed interface TodayState {
    data object Loading : TodayState

    /** The workspace has neither materials nor items. */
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
        state =
            if (library.materials == 0 && library.cards == 0 && library.questions == 0) {
                TodayState.Empty
            } else {
                TodayState.Ready(ready((today as Result.Ok).data, library))
            }
    }

    private suspend fun ready(today: TodayStudy, library: TodaySummary): TodayData {
        val workspace = WorkspaceOnlyInput(workspaceId)
        val time = (core.time.state(workspace) as? Result.Ok)?.data
        val overview = (core.stats.overview(workspace) as? Result.Ok)?.data
        val practice = (core.practice.counts(PracticeCountsInput(workspaceId)) as? Result.Ok)?.data
        return TodayData(
            today.counts,
            today.settings,
            library,
            time?.todaySeconds,
            time?.goalMinutes,
            overview?.weakest.orEmpty(),
            practice?.toPractice ?: 0,
        )
    }
}
