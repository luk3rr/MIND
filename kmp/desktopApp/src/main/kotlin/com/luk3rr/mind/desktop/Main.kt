/*
 * Filename: Main.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.luk3rr.mind.data.MindCore
import com.luk3rr.mind.ui.App
import com.luk3rr.mind.ui.AppTab

/** `-Dmind.tab=cards` opens the gallery directly, for screenshots. */
private fun initialTab(): AppTab =
    AppTab.entries.firstOrNull { it.name.equals(System.getProperty("mind.tab"), ignoreCase = true) }
        ?: AppTab.SKELETON

/** `MIND_DATA_DIR`, or the folder where the Electron app keeps its data on this system. */
private fun defaultDataDir(): String {
    System.getenv("MIND_DATA_DIR")?.let { return it }
    val windows = System.getProperty("os.name").startsWith("Windows")
    val base = if (windows) {
        System.getenv(
            "APPDATA",
        ) ?: System.getProperty("user.home")
    } else {
        "${System.getProperty("user.home")}/.config"
    }
    return "$base/mind"
}

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "MIND",
        state = rememberWindowState(width = 900.dp, height = 1000.dp),
    ) {
        App(initialTab(), { MindCore.open(it, System::currentTimeMillis) }, defaultDataDir())
    }
}
