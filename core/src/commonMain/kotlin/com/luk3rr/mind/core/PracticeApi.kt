/*
 * Filename: PracticeApi.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.CardCreated
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorsList
import com.luk3rr.mind.core.contract.ErrorsListInput
import com.luk3rr.mind.core.contract.MakeCardInput
import com.luk3rr.mind.core.contract.OpenFeedbackInput
import com.luk3rr.mind.core.contract.OpenFeedbackOutput
import com.luk3rr.mind.core.contract.PendingCount
import com.luk3rr.mind.core.contract.PracticeAnswerInput
import com.luk3rr.mind.core.contract.PracticeAnswerOutput
import com.luk3rr.mind.core.contract.PracticeCounts
import com.luk3rr.mind.core.contract.PracticeCountsInput
import com.luk3rr.mind.core.contract.PracticeNextInput
import com.luk3rr.mind.core.contract.PracticeNextOutput
import com.luk3rr.mind.core.contract.PracticeSaveSettingsInput
import com.luk3rr.mind.core.contract.PracticeSettingsInfo
import com.luk3rr.mind.core.contract.PracticeSettingsPair
import com.luk3rr.mind.core.contract.PretestAnswerInput
import com.luk3rr.mind.core.contract.PretestHistory
import com.luk3rr.mind.core.contract.PretestHistoryInput
import com.luk3rr.mind.core.contract.PretestRound
import com.luk3rr.mind.core.contract.PretestStartInput
import com.luk3rr.mind.core.contract.PretestSummary
import com.luk3rr.mind.core.contract.PretestSummaryInput
import com.luk3rr.mind.core.contract.ReleaseBlockInput
import com.luk3rr.mind.core.contract.ReleaseBlockOutput
import com.luk3rr.mind.core.contract.ReleasedCount
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.core.contract.TopicDeleteInput
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.TopicList
import com.luk3rr.mind.core.contract.TopicMergeInput
import com.luk3rr.mind.core.contract.TopicRenameInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

/** The channels of practicing questions: `practice:*`. Every method takes the input of its channel. */
interface PracticeApi {
    /** `practice:next`: the next question of the queue, with the counts. */
    suspend fun next(input: PracticeNextInput): Result<PracticeNextOutput>

    /** `practice:answer`: saves an answer; the feedback comes back only when it is already visible. */
    suspend fun answer(input: PracticeAnswerInput): Result<PracticeAnswerOutput>

    suspend fun counts(input: PracticeCountsInput): Result<PracticeCounts>

    suspend fun facets(input: WorkspaceOnlyInput): Result<StudyFacets>

    suspend fun settings(input: WorkspaceOnlyInput): Result<PracticeSettingsPair>

    suspend fun saveSettings(input: PracticeSaveSettingsInput): Result<PracticeSettingsInfo>

    /** `practice:pendingCount`: how many answers have feedback ready that was not seen yet. */
    suspend fun pendingCount(input: WorkspaceOnlyInput): Result<PendingCount>

    /** `practice:openFeedback`: the feedback that is ready, marked as seen. */
    suspend fun openFeedback(input: OpenFeedbackInput): Result<OpenFeedbackOutput>

    /** `practice:releaseBlock`: makes the feedback of a block visible and seen. */
    suspend fun releaseBlock(input: ReleaseBlockInput): Result<ReleaseBlockOutput>

    /** `practice:releaseAbandoned`: releases the feedback that waits for a block that will not end. */
    suspend fun releaseAbandoned(input: WorkspaceOnlyInput): Result<ReleasedCount>
}

/** The pre-test: `pretest:*`. Its answers never count as practice. */
interface PretestApi {
    suspend fun start(input: PretestStartInput): Result<PretestRound>

    suspend fun answer(input: PretestAnswerInput): Result<EmptyOutput>

    suspend fun summary(input: PretestSummaryInput): Result<PretestSummary>

    suspend fun history(input: PretestHistoryInput): Result<PretestHistory>
}

/** The error notebook: `errors:list` and `errors:makeCard`. */
interface NotebookApi {
    suspend fun list(input: ErrorsListInput): Result<ErrorsList>

    /** Makes (once) the card that revisits a question answered wrongly. */
    suspend fun makeCard(input: MakeCardInput): Result<CardCreated>
}

/** The topics: `topics:list`, `rename`, `merge` and `delete`. */
interface TopicsApi {
    suspend fun list(input: WorkspaceOnlyInput): Result<TopicList>

    /** Adds a topic with no items yet. */
    suspend fun create(workspaceId: Int, name: String): Result<TopicInfo> = error("not available here")

    suspend fun rename(input: TopicRenameInput): Result<TopicInfo>

    /** Moves every item of the source to the target and removes the source topic. */
    suspend fun merge(input: TopicMergeInput): Result<TopicInfo>

    /** Deletes a topic; its items stay, without a topic. */
    suspend fun delete(input: TopicDeleteInput): Result<EmptyOutput>
}
