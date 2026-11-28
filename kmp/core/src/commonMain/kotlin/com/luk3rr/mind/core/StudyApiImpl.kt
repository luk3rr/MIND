/*
 * Filename: StudyApiImpl.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyNextInput
import com.luk3rr.mind.core.contract.StudyNextOutput
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudySaveSettingsInput
import com.luk3rr.mind.core.contract.StudySettingsInfo
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.StudyUndoOutput
import com.luk3rr.mind.core.contract.TodayStudy
import com.luk3rr.mind.core.contract.TodaySummary
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.study.ReviewService
import com.luk3rr.mind.core.study.StudySettingsRules

private const val NOT_YET = "Ainda não disponível."

/** The study channels over the open workspaces. The queue and the summary arrive with the next unit. */
internal class StudyApiImpl(private val stores: OpenWorkspaces, clock: Clock, tz: TzOffset) : StudyApi {
    private val reviews = ReviewService(clock, tz)

    override suspend fun today(input: StudyTodayInput): Result<TodayStudy> = fail(ErrorCode.INTERNAL_ERROR, NOT_YET)

    override suspend fun next(input: StudyNextInput): Result<StudyNextOutput> = fail(ErrorCode.INTERNAL_ERROR, NOT_YET)

    override suspend fun rate(input: StudyRateInput): Result<EmptyOutput> =
        stores.writing(input.workspaceId) { reviews.rate(it, input) }

    override suspend fun undo(input: WorkspaceOnlyInput): Result<StudyUndoOutput> =
        stores.writing(input.workspaceId) { reviews.undo(it) }

    override suspend fun saveSettings(input: StudySaveSettingsInput): Result<StudySettingsInfo> =
        stores.writing(input.workspaceId) { StudySettingsRules.save(it, input) }

    override suspend fun summary(input: WorkspaceOnlyInput): Result<TodaySummary> =
        fail(ErrorCode.INTERNAL_ERROR, NOT_YET)
}
