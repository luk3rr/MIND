/*
 * Filename: ResizeCursor.android.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.ui.input.pointer.PointerIcon

/** A tablet with a mouse keeps its usual arrow: Compose has no resize pointer to ask Android for. */
internal actual val RESIZE_CURSOR: PointerIcon = PointerIcon.Default
