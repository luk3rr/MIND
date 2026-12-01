/*
 * Filename: PickedFile.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.staticCompositionLocalOf

/** A file the person chose: its name and its bytes. */
class PickedFile(val name: String, val bytes: ByteArray)

/** Chooses a file with one of these extensions (without the dot); `null` when the person gave up. */
typealias FileChooser = suspend (extensions: List<String>) -> PickedFile?

/** Saves bytes in a file the person names (the suggested name is the first argument); `false` when they gave up. */
typealias FileSaver = suspend (suggestedName: String, bytes: ByteArray) -> Boolean

/** How the app chooses and saves files; `null` where the device cannot. */
val LocalFileChooser = staticCompositionLocalOf<FileChooser?> { null }
val LocalFileSaver = staticCompositionLocalOf<FileSaver?> { null }
