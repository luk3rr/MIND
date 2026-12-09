/*
 * Filename: SnapshotFiles.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.Incoming
import com.luk3rr.mind.core.sync.ManifestFile
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private const val CHUNK = 64 * 1024
private val HASH = Regex("^[0-9a-f]{64}$")
private val EXTENSION = Regex("^[A-Za-z0-9]{1,10}$")
private val IMAGE_NAME = Regex("^([0-9a-f]{64})\\.([A-Za-z0-9]{1,10})$")
private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

/** The folder of the image files of a workspace folder. */
internal fun imagesDir(workspaceDir: File) = File(workspaceDir, "files/images")

/** The timestamp in ISO 8601 with milliseconds, in UTC. */
internal fun isoOf(epochMs: Long): String = STAMP.format(java.time.Instant.ofEpochMilli(epochMs))

internal fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(CHUNK)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** The name of an image file; a hash or an extension of another shape never reaches the file system. */
internal fun imageName(hash: String, ext: String): String {
    if (!HASH.matches(hash) || !EXTENSION.matches(ext)) {
        throw SyncException(SyncErrorCode.HASH_MISMATCH, "Invalid file name in the exchange.")
    }
    return "$hash.$ext"
}

/** The image files of a workspace, as the manifest lists them. */
internal fun listImages(workspaceDir: File): List<ManifestFile> =
    imagesDir(workspaceDir).listFiles().orEmpty().sortedBy { it.name }.mapNotNull { file ->
        IMAGE_NAME.matchEntire(file.name)?.let { ManifestFile(it.groupValues[1], it.groupValues[2], file.length()) }
    }

/** Sends the bytes of a file to a sink, in chunks, from its byte [from] on. */
internal fun File.copyTo(sink: ByteSink, from: Long = 0) {
    if (from > length()) throw SyncException(SyncErrorCode.FILE_MISSING, "The file is shorter than that.")
    java.io.FileInputStream(this).use { input ->
        input.channel.position(from)
        val buffer = ByteArray(CHUNK)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            sink.write(buffer, 0, read)
        }
    }
}

private const val MOVE_ATTEMPTS = 20
private const val MOVE_WAIT_MS = 100L

/**
 * Moves a file over another in one step. Windows refuses while anything still has the target open (a connection that
 * is closing, a virus scanner), so a refusal is retried for a couple of seconds before it is reported.
 */
internal fun File.replaceAtomically(target: File) {
    target.absoluteFile.parentFile?.mkdirs()
    for (attempt in 1..MOVE_ATTEMPTS) {
        try {
            Files.move(toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            return
        } catch (error: java.io.IOException) {
            if (attempt == MOVE_ATTEMPTS) throw error
            Thread.sleep(MOVE_WAIT_MS)
        }
    }
}

/** A download into a temporary file. */
internal class FileIncoming(val file: File) : Incoming {
    private var output: FileOutputStream? = null

    init {
        file.absoluteFile.parentFile?.mkdirs()
    }

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        val stream = output ?: FileOutputStream(file).also { output = it }
        stream.write(bytes, offset, length)
    }

    /** Ends the download: the file can be read now. */
    fun finish() {
        output?.close()
        output = null
        if (!file.exists()) file.createNewFile()
    }

    override fun close() {
        output?.close()
        output = null
        file.delete()
    }
}
