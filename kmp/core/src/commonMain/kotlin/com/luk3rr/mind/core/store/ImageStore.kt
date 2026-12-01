/*
 * Filename: store/ImageStore.kt
 * Created on: December 2, 2026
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
    val animated: Boolean = false,
)

/** The reads of the stored pictures; the defaults are for stores that hold none. */
interface ImageReads {
    suspend fun imageRow(hash: String): ImageRow? = null

    suspend fun allImages(): List<ImageRow> = emptyList()

    /** The `payload_json` of every item: the pictures an item points to are read from it. */
    suspend fun itemPayloads(): List<String> = emptyList()
}

/** The writes of the stored pictures, inside the transaction the store opens. */
interface ImageWriter {
    /** Adds the row of a picture; a picture that already has one is left as it is. */
    fun insertImage(row: ImageRow, createdAt: String): Unit = error("not supported")

    fun deleteImage(hash: String): Unit = error("not supported")
}

/** A file in the pictures folder of a workspace. */
data class ImageFile(val name: String, val size: Long, val modifiedMs: Long)

/** The pictures folder of one workspace (`files/images`); every name is a plain file name inside it. */
interface ImageFiles {
    suspend fun list(): List<ImageFile>

    suspend fun read(name: String): ByteArray?

    suspend fun exists(name: String): Boolean

    /** Writes the file whole or not at all. */
    suspend fun write(name: String, bytes: ByteArray)

    suspend fun delete(name: String)

    fun sha256Hex(bytes: ByteArray): String
}
