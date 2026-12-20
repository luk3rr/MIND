/*
 * Filename: FileDrop.android.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal actual fun Modifier.droppedFileTree(
    extensions: List<String>,
    onOver: (Boolean) -> Unit,
    onDrop: (DroppedFiles) -> Unit,
): Modifier = this
