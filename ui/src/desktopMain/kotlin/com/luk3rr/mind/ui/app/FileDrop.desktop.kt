/*
 * Filename: FileDrop.desktop.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import com.luk3rr.mind.core.listing.sortedByName
import java.io.File
import java.net.URI
import java.nio.file.Files

/** The file the system asks to read: its bytes are read only when its turn comes. */
fun pickedItem(file: File) = PickedItem(file.name) { file.readBytes() }

/**
 * What a drop brings: the files as they are (an unsupported one is refused later, with a message) and, for each folder,
 * the files of its subfolders with one of [extensions]. Symbolic links are not followed and no more than [limit]
 * files are taken.
 */
fun droppedTree(paths: List<File>, extensions: List<String>, limit: Int = MAX_DROPPED_FILES): DroppedFiles {
    val taken = mutableListOf<File>()
    var truncated = false
    fun take(file: File) {
        if (taken.size < limit) taken += file else truncated = true
    }
    for (path in paths) {
        when {
            Files.isSymbolicLink(path.toPath()) -> Unit

            path.isFile -> take(path)

            path.isDirectory -> path.walkTopDown()
                .onEnter { !Files.isSymbolicLink(it.toPath()) }
                .filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }
                .filter { it.extension.lowercase() in extensions }
                .toList()
                .sortedByName { it.path }
                .forEach(::take)
        }
    }
    return DroppedFiles(taken.map(::pickedItem), truncated)
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
internal actual fun Modifier.droppedFileTree(
    extensions: List<String>,
    onOver: (Boolean) -> Unit,
    onDrop: (DroppedFiles) -> Unit,
): Modifier {
    val over = rememberUpdatedState(onOver)
    val drop = rememberUpdatedState(onDrop)
    val wanted = rememberUpdatedState(extensions)
    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) = over.value(true)

            override fun onExited(event: DragAndDropEvent) = over.value(false)

            override fun onEnded(event: DragAndDropEvent) = over.value(false)

            override fun onDrop(event: DragAndDropEvent): Boolean {
                over.value(false)
                val files = event.dragData() as? DragData.FilesList ?: return false
                val paths = files.readFiles().mapNotNull { runCatching { File(URI(it)) }.getOrNull() }
                drop.value(droppedTree(paths, wanted.value))
                return true
            }
        }
    }
    return dragAndDropTarget({ it.dragData() is DragData.FilesList }, target)
}
