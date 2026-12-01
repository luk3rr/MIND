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

/** What the core verified about a stored picture. */
@Serializable
data class StoredImageInfo(val mime: String, val bytes: Int, val width: Int, val height: Int, val animated: Boolean)

/** A reference an item keeps to a picture. */
@Serializable
data class ImageRef(val hash: String, val source: String? = null, val alt: String? = null)

/** `image:put` input: the bytes of a picture the app read or received; a file of 20 MB or more needs [confirmLarge]. */
class ImagePutInput(val workspaceId: Int, val bytes: ByteArray, val confirmLarge: Boolean = false)

/** `image:put` answer: stored, or the warning that a large file waits for a yes. */
@Serializable
data class ImagePutOutput(val stored: Boolean, val ref: ImageRef?, val info: StoredImageInfo?, val warning: String?)

/** `image:stats` answer. */
@Serializable
data class ImageStats(val count: Int, val bytes: Long, val unusedCount: Int, val unusedBytes: Long)

/** `image:sweep` input; [now] removes every unused picture, otherwise the recent ones are kept. */
@Serializable
data class ImageSweepInput(val workspaceId: Int, val now: Boolean? = null) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
    }
}

/** `image:sweep` answer. */
@Serializable
data class ImageSweepOutput(val removed: Int, val freedBytes: Long)
