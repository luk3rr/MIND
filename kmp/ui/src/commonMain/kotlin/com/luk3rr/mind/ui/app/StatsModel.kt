/*
 * Filename: StatsModel.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Calibration
import com.luk3rr.mind.core.contract.MaterialStat
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StatsCalibrationInput
import com.luk3rr.mind.core.contract.StatsOverview
import com.luk3rr.mind.core.contract.StudySaveSettingsInput
import com.luk3rr.mind.core.contract.TimeStats
import com.luk3rr.mind.core.contract.TimeStatsInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

private const val MATERIALS_PER_PAGE = 10
private const val WEEK = 7
private const val MONTH = 30

/** The periods the time studied can be shown for, in days. */
val TIME_PERIODS: List<Int> = listOf(WEEK, MONTH)

/** Everything the Statistics screen shows. */
data class StatsData(val overview: StatsOverview, val calibration: Calibration, val materials: List<MaterialStat>)

sealed interface StatsScreenState {
    data object Loading : StatsScreenState

    /** Nothing was reviewed or answered yet. */
    data object Empty : StatsScreenState

    data class Failed(val message: String) : StatsScreenState

    data class Ready(val data: StatsData) : StatsScreenState
}

/** The Statistics screen: streaks, retention, activity, calibration and the progress of each material. */
class StatsModel(private val core: CoreApi, private val workspaceId: Int) {
    var state: StatsScreenState by mutableStateOf(StatsScreenState.Loading)
        private set

    val materialsPosition = ListPosition(MATERIALS_PER_PAGE)

    /** The days the time studied covers. */
    var period: Int by mutableStateOf(WEEK)
        private set

    /** The time studied in [period]; `null` while it is not read or cannot be. */
    var time: TimeStats? by mutableStateOf(null)
        private set

    suspend fun showPeriod(days: Int) {
        period = days
        loadTime()
    }

    private suspend fun loadTime() {
        time = (core.timeReport.stats(TimeStatsInput(workspaceId, period)) as? Result.Ok)?.data
    }

    /** Saves the cards a day the person aims for; the message says why it was refused, `null` when saved. */
    suspend fun saveGoal(goal: Int?): String? {
        if (goal == null) return "Informe a meta como um número."
        return when (val result = core.study.saveSettings(StudySaveSettingsInput(workspaceId, dailyGoal = goal))) {
            is Result.Ok -> null.also { load() }
            is Result.Fail -> result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
        }
    }

    suspend fun load() {
        loadTime()
        val overview = core.stats.overview(WorkspaceOnlyInput(workspaceId))
        val calibration = core.stats.calibration(StatsCalibrationInput(workspaceId))
        val materials = core.stats.materials(WorkspaceOnlyInput(workspaceId))
        val failure = listOf(overview, calibration, materials).filterIsInstance<Result.Fail>().firstOrNull()
        if (failure != null) {
            state = StatsScreenState.Failed(failure.error.message)
            return
        }
        val data =
            StatsData(
                (overview as Result.Ok).data,
                (calibration as Result.Ok).data,
                (materials as Result.Ok).data.materials,
            )
        state =
            if (data.overview.summary.totalReviews == 0 && data.overview.summary.totalAttempts == 0) {
                StatsScreenState.Empty
            } else {
                StatsScreenState.Ready(data)
            }
    }
}
