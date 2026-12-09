/*
 * Filename: FileOriginalFiles.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.FileStat
import com.luk3rr.mind.core.sync.Incoming
import com.luk3rr.mind.core.sync.OriginalFiles
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.isOriginalPath
import com.luk3rr.mind.core.sync.originalRemoval
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val HASH = Regex("^[0-9a-f]{64}$")
private const val PART = ".part"

/** A download that grows at the end of its file; closing it keeps what arrived. */
private class Appending(private val file: File) : Incoming {
    private var output: FileOutputStream? = null

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        val stream = output ?: FileOutputStream(file, true).also { output = it }
        stream.write(bytes, offset, length)
    }

    override fun close() {
        output?.close()
        output = null
    }
}

/**
 * The original files of the materials in the workspace folders of the data folder [dataDir]. Downloads grow in
 * `files/.incoming/<hash>.part` of the workspace folder, on the same disk as their place, so they move there in one
 * step.
 */
@Suppress("TooManyFunctions") // one function per operation of the port
internal class FileOriginalFiles(private val dataDir: String) : OriginalFiles {
    private fun workspaceDir(folder: String) = File(dataDir, "workspaces/$folder")

    private fun arrivals(folder: String) = File(workspaceDir(folder), "files/.incoming")

    private fun partOf(folder: String, hash: String): File {
        if (!HASH.matches(hash)) throw SyncException(SyncErrorCode.HASH_MISMATCH, "Invalid file name in the exchange.")
        return File(arrivals(folder), hash + PART)
    }

    /** The file at [storedPath], when the path is an original's and the file is inside the folder of the files. */
    private fun fileOf(folder: String, storedPath: String): File? {
        if (!isOriginalPath(storedPath)) return null
        return containedFile(workspaceDir(folder).path, storedPath)?.let(::File)
    }

    override suspend fun stat(folder: String, storedPath: String): FileStat? = withContext(Dispatchers.IO) {
        fileOf(folder, storedPath)?.let { FileStat(it.length(), it.lastModified()) }
    }

    override suspend fun hash(folder: String, storedPath: String): String = withContext(Dispatchers.IO) {
        sha256Hex(checkNotNull(fileOf(folder, storedPath)) { "the original is not there" })
    }

    override suspend fun read(folder: String, storedPath: String, from: Long, sink: ByteSink) =
        withContext(Dispatchers.IO) {
            val file = fileOf(folder, storedPath)
                ?: throw SyncException(SyncErrorCode.FILE_MISSING, "The file is not here.")
            file.copyTo(sink, from)
        }

    override suspend fun remove(folder: String, storedPath: String) {
        withContext(Dispatchers.IO) {
            originalRemoval(storedPath)?.let { File(workspaceDir(folder), it).deleteRecursively() }
        }
    }

    override suspend fun free(folder: String): Long = withContext(Dispatchers.IO) {
        generateSequence(workspaceDir(folder)) { it.parentFile }.firstOrNull { it.exists() }?.usableSpace ?: 0
    }

    override suspend fun partLength(folder: String, hash: String): Long = withContext(Dispatchers.IO) {
        partOf(folder, hash).length()
    }

    override suspend fun appendPart(folder: String, hash: String): Incoming = withContext(Dispatchers.IO) {
        partOf(folder, hash).also { it.parentFile?.mkdirs() }.let(::Appending)
    }

    override suspend fun finishPart(folder: String, hash: String, size: Long, storedPath: String): Boolean =
        withContext(Dispatchers.IO) {
            val part = partOf(folder, hash)
            val matches = isOriginalPath(storedPath) && part.length() == size && sha256Hex(part) == hash
            if (matches) {
                part.replaceAtomically(File(workspaceDir(folder), storedPath))
            } else {
                part.delete()
            }
            matches
        }

    override suspend fun discardPart(folder: String, hash: String) {
        withContext(Dispatchers.IO) { partOf(folder, hash).delete() }
    }

    override suspend fun parts(folder: String): List<String> = withContext(Dispatchers.IO) {
        arrivals(folder).listFiles().orEmpty().map {
            it.name
        }.filter { it.endsWith(PART) }.map { it.removeSuffix(PART) }
            .filter { HASH.matches(it) }
    }
}
