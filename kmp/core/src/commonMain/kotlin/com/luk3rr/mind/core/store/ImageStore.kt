/*
 * Filename: store/ImageStore.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** A row of `image`: what the core verified about a stored picture. */
data class ImageRow(
    val hash: String,
    val ext: String,
    val mime: String,
    val bytes: Int,
    val width: Int,
    val height: Int,
)

/** The reads of the stored pictures; the default is for stores that hold none. */
interface ImageReads {
    suspend fun imageRow(hash: String): ImageRow? = null
}
