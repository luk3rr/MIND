/*
 * Filename: Main.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.luk3rr.mind.ui.App

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "MIND") {
        App()
    }
}
