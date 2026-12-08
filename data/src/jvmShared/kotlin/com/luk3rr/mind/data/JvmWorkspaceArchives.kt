/*
 * Filename: JvmWorkspaceArchives.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.backup.StagedArchive
import com.luk3rr.mind.core.backup.WorkspaceArchives
import com.luk3rr.mind.core.importing.ZipFileInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

internal const val BUFFER = 64 * 1024

/** The files of a folder as paths relative to it, sorted. */
private fun listRelative(folder: File, prefix: String = ""): List<String> =
    folder.listFiles().orEmpty().sortedBy { it.name }.flatMap {
        val relative = if (prefix.isEmpty()) it.name else "$prefix/${it.name}"
        if (it.isDirectory) {
            listRelative(it, relative)
        } else if (it.isFile) {
            listOf(relative)
        } else {
            emptyList()
        }
    }.sorted()

/** An output stream that hands every piece to the sink; the zip writer is blocking, the sink is not. */
internal class SinkStream(private val sink: ByteSink) : OutputStream() {
    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        val piece = if (off == 0 && len == b.size) b else b.copyOfRange(off, off + len)
        runBlocking { sink.write(piece, len) }
    }
}

/** Adds the member [name] with the bytes of [file]. */
internal fun ZipOutputStream.putFile(name: String, file: File) {
    putNextEntry(ZipEntry(name))
    file.inputStream().use { it.copyTo(this, BUFFER) }
    closeEntry()
}

/** Adds the member [name] with [text]. */
internal fun ZipOutputStream.putText(name: String, text: String) {
    putNextEntry(ZipEntry(name))
    write(text.encodeToByteArray())
    closeEntry()
}

/** Where the backups of the workspaces deleted because another device deleted them stay, inside the data folder. */
internal const val DELETED_WORKSPACES = "deleted-workspaces"

/** The backups of the workspaces of a data folder, over the JVM. */
internal class JvmWorkspaceArchives(private val dataDir: String) : WorkspaceArchives {
    override suspend fun write(folder: String, manifestJson: String, sink: ByteSink) = withContext(Dispatchers.IO) {
        val root = File("$dataDir/workspaces/$folder")
        val scratch = Files.createTempDirectory("mind-export-").toFile()
        try {
            val snapshot = File(scratch, "workspace.db")
            vacuumInto(File(root, "workspace.db").absolutePath, snapshot.absolutePath)
            ZipOutputStream(SinkStream(sink)).use { zip ->
                zip.putText("manifest.json", manifestJson)
                zip.putFile("workspace.db", snapshot)
                val files = File(root, "files")
                for (name in listRelative(files)) zip.putFile("files/$name", File(files, name))
            }
        } finally {
            scratch.deleteRecursively()
        }
    }

    override suspend fun keep(folder: String, manifestJson: String, name: String): String =
        withContext(Dispatchers.IO) {
            val kept = File(dataDir, DELETED_WORKSPACES)
            createDirectories(kept.absolutePath)
            val base = name.removeSuffix(".zip")
            val target = generateSequence(1) { it + 1 }
                .map { File(kept, if (it == 1) "$base.zip" else "$base-$it.zip") }
                .first { !it.exists() }
            val draft = File(kept, "${target.name}.part")
            try {
                draft.outputStream().use { out ->
                    write(
                        folder,
                        manifestJson,
                        object : ByteSink {
                            override suspend fun write(bytes: ByteArray, length: Int) = out.write(bytes, 0, length)
                        },
                    )
                }
                renameFile(draft.absolutePath, target.absolutePath)
            } finally {
                draft.delete()
            }
            target.absolutePath
        }

    override suspend fun stage(source: ByteSource): StagedArchive? = withContext(Dispatchers.IO) {
        val copy = Files.createTempFile("mind-backup-", ".zip").toFile()
        try {
            copy.outputStream().use { out ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    out.write(buffer, 0, count)
                }
            }
            StagedZip(copy)
        } catch (_: java.util.zip.ZipException) {
            copy.delete()
            null
        } catch (failure: java.io.IOException) {
            copy.delete()
            if (failure.message?.contains("zip", ignoreCase = true) == true) null else throw failure
        }
    }
}

/** A backup copied to a temporary file and opened through its central directory. */
private class StagedZip(private val file: File) : StagedArchive {
    private val zip = ZipFile(file)

    override val members: List<ZipFileInfo> =
        zip.entries().asSequence().filter { !it.isDirectory }.map { ZipFileInfo(it.name, it.size) }.toList()

    override fun read(name: String, limit: Long): ByteArray? {
        val entry = zip.getEntry(name) ?: return null
        zip.getInputStream(entry).use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > limit) return null
                out.write(buffer, 0, count)
            }
            return out.toByteArray()
        }
    }

    override suspend fun extract(directory: String, budget: Long): Boolean = withContext(Dispatchers.IO) {
        var left = budget
        for (entry in zip.entries().asSequence().filter { !it.isDirectory && it.name != "manifest.json" }) {
            val target = File(directory, entry.name)
            target.parentFile?.mkdirs()
            zip.getInputStream(entry).use { input ->
                target.outputStream().use { out ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        // The real size is counted, so a header that lies about it cannot fill the disk.
                        left -= count
                        if (left < 0) return@withContext false
                        out.write(buffer, 0, count)
                    }
                }
            }
        }
        File(directory, "workspace.db").takeIf { it.isFile }?.let { forgetSyncLog(it.absolutePath) }
        true
    }

    override fun close() {
        zip.close()
        file.delete()
    }
}
