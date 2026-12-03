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
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

private const val MATERIALS_PER_PAGE = 10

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

    suspend fun load() {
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
