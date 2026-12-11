/*
 * Filename: ReadingView.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * How much of the app is around the pages. In the reading mode everything of the app is out of sight and a tap on the
 * pages brings a floating bar; the focus mode is the reading mode with the whole screen of the device. Neither is
 * remembered between runs.
 */
class ReadingView {
    /** The reading mode is on. */
    var reading by mutableStateOf(false)
        private set

    /** The reading mode takes the whole screen. */
    var focus by mutableStateOf(false)
        private set

    /** The floating bar of the reading mode is on screen. */
    var controls by mutableStateOf(false)
        private set

    fun toggle() {
        if (reading) leave() else reading = true
    }

    /** Turns the whole screen on or off, entering the reading mode when it is off. */
    fun toggleFocus() {
        focus = !focus
        reading = true
    }

    fun toggleControls() {
        controls = !controls
    }

    fun hideControls() {
        controls = false
    }

    fun leave() {
        reading = false
        focus = false
        controls = false
    }
}
