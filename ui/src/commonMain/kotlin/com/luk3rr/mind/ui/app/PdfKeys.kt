/*
 * Filename: PdfKeys.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/**
 * The keys of the open PDFs: Ctrl+Tab and Ctrl+Shift+Tab go to the next and the previous one, Ctrl+W closes the one
 * on screen and Ctrl+T asks for another one. The window of the app passes its keys to [onKey] before anything inside
 * it sees them.
 */
class PdfKeys {
    /** Goes [Int] tabs forward; `false` when no PDF is open. */
    internal var step: ((Int) -> Boolean)? = null

    /** Closes the PDF on screen; `false` when none is. */
    internal var close: (() -> Boolean)? = null

    /** Asks for another PDF to open; `false` when no PDF is open. */
    internal var another: (() -> Boolean)? = null

    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown || !(event.isCtrlPressed || event.isMetaPressed)) return false
        return when (event.key) {
            Key.Tab -> step?.invoke(if (event.isShiftPressed) -1 else 1) == true
            Key.W -> close?.invoke() == true
            Key.T -> another?.invoke() == true
            else -> false
        }
    }
}
