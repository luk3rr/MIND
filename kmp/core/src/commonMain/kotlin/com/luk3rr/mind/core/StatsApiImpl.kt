/*
 * Filename: StatsApiImpl.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.Calibration
import com.luk3rr.mind.core.contract.MaterialStats
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StatsCalibrationInput
import com.luk3rr.mind.core.contract.StatsOverview
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.stats.StatsService

private const val DEFAULT_DAYS = 30

/** The statistics channels over the open workspaces; they only read. */
internal class StatsApiImpl(private val stores: OpenWorkspaces, clock: Clock, tz: TzOffset) : StatsApi {
    private val stats = StatsService(clock, tz)

    override suspend fun overview(input: WorkspaceOnlyInput): Result<StatsOverview> =
        stores.reading(input.workspaceId) { Result.Ok(stats.overview(it)) }

    override suspend fun calibration(input: StatsCalibrationInput): Result<Calibration> =
        stores.reading(input.workspaceId) { Result.Ok(stats.calibration(it, input.days ?: DEFAULT_DAYS)) }

    override suspend fun materials(input: WorkspaceOnlyInput): Result<MaterialStats> =
        stores.reading(input.workspaceId) { Result.Ok(MaterialStats(stats.materialStats(it))) }
}
