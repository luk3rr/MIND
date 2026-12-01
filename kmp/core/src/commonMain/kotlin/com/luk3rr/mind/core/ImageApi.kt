/*
 * Filename: ImageApi.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ImageData
import com.luk3rr.mind.core.contract.ImageGetInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import kotlin.io.encoding.Base64

private val SAFE_EXTENSION = Regex("^(png|jpg|gif|webp)$")

/** The picture channels: `image:get`. */
interface ImageApi {
    suspend fun get(input: ImageGetInput): Result<ImageData>
}

/** Reads a picture of a workspace: its verified row and its file, named by the hash. */
internal class ImageApiImpl(
    private val stores: OpenWorkspaces,
    private val readFile: suspend (workspaceId: Int, fileName: String) -> ByteArray?,
) : ImageApi {
    override suspend fun get(input: ImageGetInput): Result<ImageData> = stores.reading(input.workspaceId) { store ->
        val row = store.imageRow(input.hash)?.takeIf { SAFE_EXTENSION.matches(it.ext) }
        val bytes = row?.let { readFile(input.workspaceId, "${it.hash}.${it.ext}") }
        if (row == null || bytes == null) {
            fail(ErrorCode.IMAGE_NOT_FOUND, "A imagem não foi encontrada.")
        } else {
            val dataUrl = "data:${row.mime};base64," + Base64.encode(bytes)
            Result.Ok(ImageData(dataUrl, row.mime, row.bytes, row.width, row.height))
        }
    }
}
