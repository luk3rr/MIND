/*
 * Filename: PictureTransfer.android.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

internal actual fun clipboardPictures(): List<ByteArray> = emptyList()

@Composable
internal actual fun Modifier.droppedPictures(onOver: (Boolean) -> Unit, onDrop: (List<ByteArray>) -> Unit) = this
