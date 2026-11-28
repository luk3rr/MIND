/*
 * Filename: Main.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package io.github.mind.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import io.github.mind.ui.App

fun main() =
    application {
        Window(onCloseRequest = ::exitApplication, title = "MIND") {
            App()
        }
    }
