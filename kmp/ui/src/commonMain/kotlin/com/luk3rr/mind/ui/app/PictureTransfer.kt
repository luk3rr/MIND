/*
 * Filename: PictureTransfer.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/** The pictures that are on the clipboard now; empty when it holds something else, such as text. */
val LocalClipboardPictures = staticCompositionLocalOf<() -> List<ByteArray>> { ::clipboardPictures }

internal expect fun clipboardPictures(): List<ByteArray>

/**
 * Takes the files dragged from outside the app and dropped here, as bytes. [onOver] tells whether files are being held
 * over the place. Platforms without dragging of files leave the modifier as it is.
 */
@Composable
internal expect fun Modifier.droppedPictures(onOver: (Boolean) -> Unit, onDrop: (List<ByteArray>) -> Unit): Modifier
