/*
 * Filename: AuthoringApi.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.authoring.AuthoringService
import com.luk3rr.mind.core.contract.CreateItemInput
import com.luk3rr.mind.core.contract.CreatedItem
import com.luk3rr.mind.core.contract.ResolveSourceInput
import com.luk3rr.mind.core.contract.ResolvedSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.images.ImageService
import com.luk3rr.mind.core.workspaces.TextNormalizer

/** The channels of items written by hand: `items:create` and `source:resolve`. */
interface AuthoringApi {
    suspend fun create(input: CreateItemInput): Result<CreatedItem>

    suspend fun resolveSource(input: ResolveSourceInput): Result<ResolvedSource>
}

internal class AuthoringApiImpl(
    private val stores: OpenWorkspaces,
    normalizer: TextNormalizer,
    nowMs: () -> Long,
    pictures: ImageService,
) : AuthoringApi {
    private val authoring = AuthoringService(normalizer, nowMs, pictures)

    override suspend fun create(input: CreateItemInput) =
        stores.writing(input.workspaceId) { authoring.create(it, input) }

    override suspend fun resolveSource(input: ResolveSourceInput) =
        stores.reading(input.workspaceId) { authoring.resolve(it, input) }
}
