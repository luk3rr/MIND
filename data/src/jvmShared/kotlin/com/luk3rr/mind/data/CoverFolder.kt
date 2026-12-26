/*
 * Filename: CoverFolder.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.library.CoverFiles
import com.luk3rr.mind.core.sync.FileStat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val PARTIAL = ".part"

/** A folder of cached covers, of books or of materials; a cover is written aside and renamed, so it is never half. */
internal class CoverFolder(private val folder: File) {
    suspend fun save(name: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        folder.mkdirs()
        val partial = File(folder, "$name$PARTIAL")
        partial.writeBytes(bytes)
        Files.move(partial.toPath(), File(folder, name).toPath(), StandardCopyOption.REPLACE_EXISTING)
        Unit
    }

    suspend fun read(name: String): ByteArray? = withContext(Dispatchers.IO) {
        File(folder, name).takeIf { it.isFile }?.readBytes()
    }

    suspend fun has(name: String) = withContext(Dispatchers.IO) { File(folder, name).isFile }

    suspend fun names(): List<String> = withContext(Dispatchers.IO) {
        folder.list().orEmpty().filterNot { it.endsWith(PARTIAL) }
    }

    suspend fun delete(name: String) = withContext(Dispatchers.IO) {
        File(folder, name).delete()
        Unit
    }
}

internal actual fun coverFilesOf(path: String): CoverFiles {
    val covers = CoverFolder(File(path))
    return object : CoverFiles {
        override suspend fun stat(path: String): FileStat? = withContext(Dispatchers.IO) {
            File(path).takeIf { it.isFile }?.let { FileStat(it.length(), it.lastModified()) }
        }

        override suspend fun read(name: String) = covers.read(name)

        override suspend fun save(name: String, bytes: ByteArray) = covers.save(name, bytes)

        override suspend fun names() = covers.names()

        override suspend fun delete(name: String) = covers.delete(name)
    }
}
