/*
 * Filename: ImageApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ImageData
import com.luk3rr.mind.core.contract.ImageGetInput
import com.luk3rr.mind.core.contract.ImagePutInput
import com.luk3rr.mind.core.contract.ImagePutOutput
import com.luk3rr.mind.core.contract.ImageStats
import com.luk3rr.mind.core.contract.ImageSweepInput
import com.luk3rr.mind.core.contract.ImageSweepOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.images.ImageService

/** The picture channels: `image:get`, `put`, `stats` and `sweep`. */
interface ImageApi {
    suspend fun get(input: ImageGetInput): Result<ImageData>

    suspend fun put(input: ImagePutInput): Result<ImagePutOutput>

    suspend fun stats(input: WorkspaceOnlyInput): Result<ImageStats>

    suspend fun sweep(input: ImageSweepInput): Result<ImageSweepOutput>
}

internal class ImageApiImpl(private val stores: OpenWorkspaces, private val images: ImageService) : ImageApi {
    override suspend fun get(input: ImageGetInput) =
        stores.reading(input.workspaceId) { images.get(input.workspaceId, it, input.hash) }

    override suspend fun put(input: ImagePutInput) = stores.writing(input.workspaceId) { images.put(it, input) }

    override suspend fun stats(input: WorkspaceOnlyInput) =
        stores.writing(input.workspaceId) { Result.Ok(images.stats(input.workspaceId, it)) }

    override suspend fun sweep(input: ImageSweepInput) = stores.writing(input.workspaceId) {
        Result.Ok(
            if (input.now ==
                true
            ) {
                images.sweep(input.workspaceId, it, 0)
            } else {
                images.sweep(input.workspaceId, it)
            },
        )
    }
}
