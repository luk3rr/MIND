/*
 * Filename: BackupPicker.desktop.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Asks where to save a backup with the file dialog of the system and writes it there; `false` when they gave up. */
suspend fun saveBackupDialog(suggestedName: String, write: suspend (ByteSink) -> Unit): Boolean {
    val target = withContext(Dispatchers.IO) {
        val dialog = FileDialog(null as Frame?, "Salvar backup", FileDialog.SAVE)
        dialog.file = suggestedName
        dialog.isVisible = true
        dialog.file?.let { File(dialog.directory, it) }
    } ?: return false
    withContext(Dispatchers.IO) { writeBackupFile(target, write) }
    return true
}

/**
 * Writes a backup into a file beside [target] and only then gives it the chosen name, so a failure halfway leaves no
 * incomplete file and never spoils an earlier backup with the same name.
 */
suspend fun writeBackupFile(target: File, write: suspend (ByteSink) -> Unit) {
    val draft = File(target.parentFile, target.name + ".part")
    var done = false
    try {
        draft.outputStream().use { out ->
            write(object : ByteSink {
                override suspend fun write(bytes: ByteArray, length: Int) = out.write(bytes, 0, length)
            })
        }
        val from = draft.toPath()
        val to = target.toPath()
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING)
        }
        done = true
    } finally {
        if (!done) draft.delete()
    }
}

/** Asks which backup to read with the file dialog of the system; `null` when the person gave up. */
suspend fun chooseBackupDialog(): ByteSource? = withContext(Dispatchers.IO) {
    val dialog = FileDialog(null as Frame?, "Escolher backup", FileDialog.LOAD)
    dialog.setFilenameFilter { _, name -> name.lowercase().endsWith(".zip") }
    dialog.isVisible = true
    val file = dialog.file?.let { File(dialog.directory, it) }?.takeIf { it.isFile } ?: return@withContext null
    val input = file.inputStream()
    object : ByteSource {
        override val name = file.name

        override suspend fun read(buffer: ByteArray): Int = input.read(buffer)

        override fun close() = input.close()
    }
}
