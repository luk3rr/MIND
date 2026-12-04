/*
 * Filename: AssistApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.assist.AssistService
import com.luk3rr.mind.core.contract.AssistInput
import com.luk3rr.mind.core.contract.AssistProposal
import com.luk3rr.mind.core.contract.Result

/** The help of the model with an item: `assist:improve`. It only proposes; nothing is stored. */
interface AssistApi {
    suspend fun improve(input: AssistInput): Result<AssistProposal>
}

internal class AssistApiImpl(private val stores: OpenWorkspaces, private val service: AssistService) : AssistApi {
    override suspend fun improve(input: AssistInput) = stores.reading(input.workspaceId) { service.improve(input) }
}
