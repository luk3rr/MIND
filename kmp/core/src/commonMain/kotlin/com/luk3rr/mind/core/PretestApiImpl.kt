/*
 * Filename: PretestApiImpl.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.CardCreated
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorsList
import com.luk3rr.mind.core.contract.ErrorsListInput
import com.luk3rr.mind.core.contract.MakeCardInput
import com.luk3rr.mind.core.contract.PretestAnswerInput
import com.luk3rr.mind.core.contract.PretestHistory
import com.luk3rr.mind.core.contract.PretestHistoryInput
import com.luk3rr.mind.core.contract.PretestRound
import com.luk3rr.mind.core.contract.PretestStartInput
import com.luk3rr.mind.core.contract.PretestSummary
import com.luk3rr.mind.core.contract.PretestSummaryInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.notebook.NotebookService
import com.luk3rr.mind.core.practice.PretestService

/** The pre-test channels over the open workspaces. */
internal class PretestApiImpl(private val stores: OpenWorkspaces, clock: Clock, tz: TzOffset, ids: IdSource) :
    PretestApi {
    private val pretest = PretestService(clock, tz, ids)

    override suspend fun start(input: PretestStartInput): Result<PretestRound> =
        stores.reading(input.workspaceId) { pretest.start(it, input.materialId, input.count) }

    override suspend fun answer(input: PretestAnswerInput): Result<EmptyOutput> =
        stores.writing(input.workspaceId) { pretest.answer(it, input) }

    override suspend fun summary(input: PretestSummaryInput): Result<PretestSummary> =
        stores.reading(input.workspaceId) { pretest.summary(it, input.roundId) }

    override suspend fun history(input: PretestHistoryInput): Result<PretestHistory> =
        stores.reading(input.workspaceId) { Result.Ok(pretest.history(it, input.materialId)) }
}

/** The error notebook channels over the open workspaces. */
internal class NotebookApiImpl(private val stores: OpenWorkspaces, clock: Clock) : NotebookApi {
    private val notebook = NotebookService(clock)

    override suspend fun list(input: ErrorsListInput): Result<ErrorsList> =
        stores.reading(input.workspaceId) { Result.Ok(notebook.list(it, input.topicId)) }

    override suspend fun makeCard(input: MakeCardInput): Result<CardCreated> =
        stores.writing(input.workspaceId) { notebook.createCard(it, input.questionId) }
}
