/*
 * Filename: FileDrop.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Takes the files and folders dragged from outside the app and dropped here, keeping what has one of [extensions]
 * (folders are read with their subfolders). [onOver] tells whether files are being held over the place. Platforms
 * without dragging of files leave the modifier as it is.
 */
@Composable
internal expect fun Modifier.droppedFileTree(
    extensions: List<String>,
    onOver: (Boolean) -> Unit,
    onDrop: (DroppedFiles) -> Unit,
): Modifier
