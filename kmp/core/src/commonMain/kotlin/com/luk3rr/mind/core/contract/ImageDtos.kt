/*
 * Filename: contract/ImageDtos.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private val IMAGE_HASH = Regex("^[0-9a-f]{64}$")

/** `image:get` input; the hash is the SHA-256 of the file in lower-case hex. */
@Serializable
data class ImageGetInput(val workspaceId: Int, val hash: String) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(IMAGE_HASH.matches(hash)) { "hash is 64 hex characters" }
    }
}

/** `image:get` answer: the picture as a data URL, with the type the core verified. */
@Serializable
data class ImageData(val dataUrl: String, val mime: String, val bytes: Int, val width: Int, val height: Int)
