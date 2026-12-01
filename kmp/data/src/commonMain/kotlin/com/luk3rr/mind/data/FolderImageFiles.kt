/*
 * Filename: FolderImageFiles.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.store.ImageFile
import com.luk3rr.mind.core.store.ImageFiles

/** The pictures folder of a workspace; only plain file names inside it are ever touched. */
internal class FolderImageFiles(private val directory: String) : ImageFiles {
    private fun plain(name: String) = name.isNotEmpty() && ".." !in name && name.none { it == '/' || it == '\\' }

    private fun pathOf(name: String): String? = if (plain(name)) "$directory/$name" else null

    override suspend fun list(): List<ImageFile> = listFiles(directory).map { (name, size, modified) ->
        ImageFile(name, size, modified)
    }

    override suspend fun read(name: String): ByteArray? = pathOf(name)?.let(::readBytesOrNull)

    override suspend fun exists(name: String): Boolean = pathOf(name)?.let(::fileExists) == true

    override suspend fun write(name: String, bytes: ByteArray) {
        writeBytesAtomically(checkNotNull(pathOf(name)) { "not a plain file name" }, bytes)
    }

    override suspend fun delete(name: String) {
        pathOf(name)?.let(::deleteFile)
    }

    override fun sha256Hex(bytes: ByteArray): String = com.luk3rr.mind.data.sha256Hex(bytes)
}
