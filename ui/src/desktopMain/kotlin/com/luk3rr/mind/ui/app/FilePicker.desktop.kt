/*
 * Filename: FilePicker.desktop.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.listing.sortedByName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.swing.JFileChooser

/** Opens the file chooser of the system for files with these extensions and reads the one the person chose. */
suspend fun pickFileDialog(extensions: List<String>): PickedFile? = withContext(Dispatchers.IO) {
    val dialog = FileDialog(null as Frame?, "Escolher arquivo", FileDialog.LOAD)
    dialog.setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in extensions }
    dialog.isVisible = true
    val name = dialog.file ?: return@withContext null
    File(dialog.directory, name).takeIf { it.isFile }?.let { PickedFile(name, it.readBytes()) }
}

/** Opens the file chooser of the system for several files at once; the bytes are read when each one's turn comes. */
suspend fun pickFilesDialog(extensions: List<String>): List<PickedItem> = withContext(Dispatchers.IO) {
    val dialog = FileDialog(null as Frame?, "Escolher arquivos", FileDialog.LOAD)
    dialog.isMultipleMode = true
    dialog.setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in extensions }
    dialog.isVisible = true
    dialog.files.filter { it.isFile }.sortedByName { it.name }.map(::pickedItem)
}

/** Asks where to save a file and writes the bytes there; `false` when the person gave up. */
suspend fun saveFileDialog(suggestedName: String, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
    val dialog = FileDialog(null as Frame?, "Salvar arquivo", FileDialog.SAVE)
    dialog.file = suggestedName
    dialog.isVisible = true
    val name = dialog.file ?: return@withContext false
    File(dialog.directory, name).writeBytes(bytes)
    true
}

/** Asks the person for a folder with the chooser of the system; `null` when they gave up. */
suspend fun pickFolderDialog(): String? = withContext(Dispatchers.IO) {
    val chooser = JFileChooser().apply {
        dialogTitle = "Escolher a pasta dos livros"
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        isAcceptAllFileFilterUsed = false
    }
    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile?.absolutePath else null
}
