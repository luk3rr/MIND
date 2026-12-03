/*
 * Filename: SelectionApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SelectionEstimate
import com.luk3rr.mind.core.contract.SelectionRequest
import com.luk3rr.mind.core.contract.SelectionResult
import com.luk3rr.mind.core.generation.SelectionService

/** Items written from a passage marked in the reader: `selection:estimate` and `selection:generate`. */
interface SelectionApi {
    suspend fun estimate(input: SelectionRequest): Result<SelectionEstimate>

    /** Asks the model for drafts; nothing is stored. */
    suspend fun generate(input: SelectionRequest): Result<SelectionResult>
}

internal class SelectionApiImpl(private val stores: OpenWorkspaces, private val service: SelectionService) :
    SelectionApi {
    override suspend fun estimate(input: SelectionRequest) =
        stores.reading(input.workspaceId) { service.estimate(it, input) }

    override suspend fun generate(input: SelectionRequest) =
        stores.reading(input.workspaceId) { service.generate(it, input) }
}
