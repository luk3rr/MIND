/*
 * Filename: GenerationApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.CancelOutput
import com.luk3rr.mind.core.contract.GenerationEstimate
import com.luk3rr.mind.core.contract.GenerationRequest
import com.luk3rr.mind.core.contract.GenerationRunInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.core.generation.GenerationService

/** The generation channels: `generation:estimate`, `start`, `cancel` and `get` (`list` is part of the review). */
interface GenerationApi {
    suspend fun estimate(input: GenerationRequest): Result<GenerationEstimate>

    /** Creates a run and generates it in the background; the run comes back as queued. */
    suspend fun start(input: GenerationRequest): Result<RunView>

    suspend fun cancel(input: GenerationRunInput): Result<CancelOutput>

    suspend fun get(input: GenerationRunInput): Result<RunView>
}

internal class GenerationApiImpl(private val stores: OpenWorkspaces, private val generation: GenerationService) :
    GenerationApi {
    override suspend fun estimate(input: GenerationRequest) = generation.estimate(input)

    override suspend fun start(input: GenerationRequest) = generation.start(input)

    override suspend fun cancel(input: GenerationRunInput) =
        stores.reading(input.workspaceId) { generation.cancel(it, input.workspaceId, input.runId) }

    override suspend fun get(input: GenerationRunInput) =
        stores.reading(input.workspaceId) { generation.get(it, input.runId) }
}
