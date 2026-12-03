/*
 * Filename: Main.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.luk3rr.mind.data.JmdnsDiscovery
import com.luk3rr.mind.data.MindCore
import com.luk3rr.mind.data.MindSync
import com.luk3rr.mind.ui.App
import com.luk3rr.mind.ui.AppTab
import com.luk3rr.mind.ui.app.DesktopMemory
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.QuickSwitch
import com.luk3rr.mind.ui.app.ReaderWindowHost
import com.luk3rr.mind.ui.app.UpdateNotices
import com.luk3rr.mind.ui.app.chooseBackupDialog
import com.luk3rr.mind.ui.app.pickFileDialog
import com.luk3rr.mind.ui.app.pickImageFile
import com.luk3rr.mind.ui.app.saveBackupDialog
import com.luk3rr.mind.ui.app.saveFileDialog
import java.io.File
import kotlin.system.exitProcess

/** `-Dmind.tab=cards` opens the diagnostic app (skeleton, gallery of cards) instead of the app, for screenshots. */
private fun diagnosticTab(): AppTab? =
    AppTab.entries.firstOrNull { it.name.equals(System.getProperty("mind.tab"), ignoreCase = true) }

private fun configBase(): String {
    val windows = System.getProperty("os.name").startsWith("Windows")
    return if (windows) {
        System.getenv("APPDATA") ?: System.getProperty("user.home")
    } else {
        "${System.getProperty("user.home")}/.config"
    }
}

/** The folder where the Electron app keeps its data: the new app must never write there. */
private fun electronDataDir(): String = "${configBase()}/mind"

/** `MIND_DATA_DIR`, or a folder of the new app, to hold a copy of the data of the Electron app. */
private fun defaultDataDir(): String = System.getenv("MIND_DATA_DIR") ?: "${configBase()}/mind-kmp"

/** What other devices call this computer: its host name. */
private fun deviceName(): String = runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrDefault("PC")

/** The version of the installer, given by the build. */
internal fun appVersion(): String = System.getProperty("mind.version") ?: "0.0.0"

/** Only the installed app looks for new versions by itself; `MIND_UPDATE_CHECK` forces it on (`1`) or off (`0`). */
private fun updateNotices(): UpdateNotices {
    val installed = System.getProperty("jpackage.app-path") != null
    val asked = System.getenv("MIND_UPDATE_CHECK")
    return UpdateNotices(automatic = asked != "0" && (asked == "1" || installed))
}

/** A window of the reader, which comes to the front each time [raise] changes. */
@Composable
private fun ReaderWindow(title: String, raise: Int, onClose: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberWindowState(width = 900.dp, height = 1000.dp)
    Window(onCloseRequest = onClose, title = title, state = state) {
        LaunchedEffect(raise) {
            state.isMinimized = false
            window.toFront()
            window.requestFocus()
        }
        content()
    }
}

/** `--self-test <fixtures folder>` checks a packaged app and leaves; without arguments the app opens. */
fun main(args: Array<String>) {
    if (args.firstOrNull() == "--self-test") exitProcess(selfTest(File(args.getOrElse(1) { "fixtures" })))
    window()
}

/** Where the app remembers the window and where the person was; beside the data folder, never inside it. */
private fun sessionMemory(): DesktopMemory =
    DesktopMemory(File("${configBase()}/mind-kmp-session.properties"), System.getenv("MIND_DATA_DIR"))

private fun window() = application {
    val memory = remember { sessionMemory() }
    val quickSwitch = remember { QuickSwitch() }
    Window(
        onCloseRequest = ::exitApplication,
        title = "MIND",
        state = rememberMainWindowState(memory),
        onPreviewKeyEvent = quickSwitch::onKey,
    ) {
        val open = { dir: String ->
            MindSync.openCore(dir, System::currentTimeMillis, appVersion = appVersion())
        }
        val diagnostic = diagnosticTab()
        if (diagnostic != null) {
            App(diagnostic, open, defaultDataDir())
        } else {
            MindApp(
                open,
                defaultDataDir(),
                System::currentTimeMillis,
                MindCore::deviceTzOffset,
                setOf(electronDataDir()),
                openSync = { dir, core ->
                    MindSync.open(dir, core, JmdnsDiscovery(), deviceName(), System::currentTimeMillis, appVersion())
                },
                pickImage = ::pickImageFile,
                pickFile = ::pickFileDialog,
                saveFile = ::saveFileDialog,
                saveBackup = ::saveBackupDialog,
                chooseBackup = ::chooseBackupDialog,
                updates = updateNotices(),
                memory = memory,
                quickSwitch = quickSwitch,
                readerWindow = ReaderWindowHost { title, raise, onClose, content ->
                    ReaderWindow(title, raise, onClose, content)
                },
            )
        }
    }
}
