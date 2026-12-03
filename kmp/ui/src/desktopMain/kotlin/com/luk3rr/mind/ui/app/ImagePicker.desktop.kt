/*
 * Filename: ImagePicker.desktop.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

internal val PICTURE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp")

/** Opens the file chooser of the system and reads the picture the person chose; `null` when they gave up. */
suspend fun pickImageFile(): ByteArray? = withContext(Dispatchers.IO) {
    val dialog = FileDialog(null as Frame?, "Escolher imagem", FileDialog.LOAD)
    dialog.setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in PICTURE_EXTENSIONS }
    dialog.isVisible = true
    val name = dialog.file ?: return@withContext null
    File(dialog.directory, name).takeIf { it.isFile }?.readBytes()
}
