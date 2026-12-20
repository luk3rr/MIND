/*
 * Filename: PickedFile.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.staticCompositionLocalOf
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource

/** A file the person chose: its name and its bytes. */
class PickedFile(val name: String, val bytes: ByteArray)

/** A file the person chose whose bytes are read only when its turn comes, so many large files never sit in memory. */
class PickedItem(val name: String, val read: suspend () -> ByteArray)

/** Chooses files with one of these extensions (without the dot); empty when the person gave up. */
typealias MultiFileChooser = suspend (extensions: List<String>) -> List<PickedItem>

/** The most files taken from one drop of folders; the rest is left out and the person is told. */
const val MAX_DROPPED_FILES = 500

/** Files dropped from outside the app: the ones to add and whether a folder had more than the app takes. */
class DroppedFiles(val items: List<PickedItem>, val truncated: Boolean = false)

/** Chooses a file with one of these extensions (without the dot); `null` when the person gave up. */
typealias FileChooser = suspend (extensions: List<String>) -> PickedFile?

/** Chooses a folder of the device and gives its path; `null` when the person gave up. */
typealias FolderChooser = suspend () -> String?

/** Saves bytes in a file the person names (the suggested name is the first argument); `false` when they gave up. */
typealias FileSaver = suspend (suggestedName: String, bytes: ByteArray) -> Boolean

/** How the app chooses and saves files; `null` where the device cannot. */
val LocalFileChooser = staticCompositionLocalOf<FileChooser?> { null }
val LocalMultiFileChooser = staticCompositionLocalOf<MultiFileChooser?> { null }
val LocalFileSaver = staticCompositionLocalOf<FileSaver?> { null }

/** How the app asks for a folder; `null` where the device cannot, and the path is typed instead. */
val LocalFolderChooser = staticCompositionLocalOf<FolderChooser?> { null }

/** Asks where to save a backup and runs the writing into the file the person named; `false` when they gave up. */
typealias BackupSaver = suspend (suggestedName: String, write: suspend (ByteSink) -> Unit) -> Boolean

/** Asks which backup to read; the source is closed by whoever reads it. `null` when the person gave up. */
typealias BackupChooser = suspend () -> ByteSource?

val LocalBackupSaver = staticCompositionLocalOf<BackupSaver?> { null }
val LocalBackupChooser = staticCompositionLocalOf<BackupChooser?> { null }
