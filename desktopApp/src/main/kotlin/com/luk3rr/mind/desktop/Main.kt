/*
 * Filename: Main.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.luk3rr.mind.data.JmdnsDiscovery
import com.luk3rr.mind.data.MindCore
import com.luk3rr.mind.data.MindSync
import com.luk3rr.mind.ui.App
import com.luk3rr.mind.ui.AppTab
import com.luk3rr.mind.ui.app.AppBrand
import com.luk3rr.mind.ui.app.BackKey
import com.luk3rr.mind.ui.app.DesktopMemory
import com.luk3rr.mind.ui.app.LocalWindowFullscreen
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.PdfKeys
import com.luk3rr.mind.ui.app.QuickSwitch
import com.luk3rr.mind.ui.app.ReaderWindowHost
import com.luk3rr.mind.ui.app.UpdateNotices
import com.luk3rr.mind.ui.app.chooseBackupDialog
import com.luk3rr.mind.ui.app.pickFileDialog
import com.luk3rr.mind.ui.app.pickFilesDialog
import com.luk3rr.mind.ui.app.pickFolderDialog
import com.luk3rr.mind.ui.app.pickImageFile
import com.luk3rr.mind.ui.app.saveBackupDialog
import com.luk3rr.mind.ui.app.saveFileDialog
import org.jetbrains.skia.Image
import java.io.File
import kotlin.system.exitProcess

/** `-Dmind.tab=cards` opens the diagnostic app (skeleton, gallery of cards) instead of the app, for screenshots. */
private fun diagnosticTab(): AppTab? =
    AppTab.entries.firstOrNull { it.name.equals(System.getProperty("mind.tab"), ignoreCase = true) }

private fun configBase(): String {
    // `MIND_CONFIG_DIR` keeps a throwaway run (`make run-dev`) from touching what the real app remembers.
    System.getenv("MIND_CONFIG_DIR")?.let { return it }
    val windows = System.getProperty("os.name").startsWith("Windows")
    return if (windows) {
        System.getenv("APPDATA") ?: System.getProperty("user.home")
    } else {
        "${System.getProperty("user.home")}/.config"
    }
}

/** `MIND_DATA_DIR`, or the data folder of MIND, the same the app used before it was rewritten. */
private fun defaultDataDir(): String = System.getenv("MIND_DATA_DIR") ?: "${configBase()}/mind"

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
    // Ctrl+W closes this window as it closes a tab in the main one.
    val keys = { event: KeyEvent ->
        val close = event.type == KeyEventType.KeyDown && event.key == Key.W &&
            (event.isCtrlPressed || event.isMetaPressed)
        if (close) onClose()
        close
    }
    val fullscreen = rememberFullscreen(state)
    Window(onCloseRequest = onClose, title = title, state = state, onPreviewKeyEvent = keys) {
        LaunchedEffect(raise) {
            state.isMinimized = false
            window.toFront()
            window.requestFocus()
        }
        CompositionLocalProvider(LocalWindowFullscreen provides fullscreen, content = content)
    }
}

/** The icon of the app, for the window and the side menu. */
private fun appIcon(): ImageBitmap? = Thread.currentThread().contextClassLoader
    .getResourceAsStream("mind-icon.png")
    ?.use { Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap() }

/** `--self-test <fixtures folder>` checks a packaged app and leaves; without arguments the app opens. */
fun main(args: Array<String>) {
    if (args.firstOrNull() == "--self-test") exitProcess(selfTest(File(args.getOrElse(1) { "fixtures" })))
    window()
}

/** Where the app remembers the window and where the person was; beside the data folder, never inside it. */
private fun sessionMemory(): DesktopMemory =
    DesktopMemory(File("${configBase()}/mind-session.properties"), System.getenv("MIND_DATA_DIR"))

private fun window() = application {
    val memory = remember { sessionMemory() }
    val quickSwitch = remember { QuickSwitch() }
    val backKey = remember { BackKey() }
    val pdfKeys = remember { PdfKeys() }
    val icon = remember { appIcon() }
    val state = rememberMainWindowState(memory)
    val fullscreen = rememberFullscreen(state)
    Window(
        onCloseRequest = ::exitApplication,
        title = "MIND",
        icon = icon?.let(::BitmapPainter),
        state = state,
        onPreviewKeyEvent = { quickSwitch.onKey(it) || pdfKeys.onKey(it) },
        onKeyEvent = backKey::onKey,
    ) {
        val open = { dir: String ->
            MindSync.openCore(dir, System::currentTimeMillis, appVersion = appVersion())
        }
        val diagnostic = diagnosticTab()
        if (diagnostic != null) {
            App(diagnostic, open, defaultDataDir())
        } else {
            CompositionLocalProvider(LocalWindowFullscreen provides fullscreen) {
                MindApp(
                    open,
                    defaultDataDir(),
                    System::currentTimeMillis,
                    MindCore::deviceTzOffset,
                    openSync = { dir, core ->
                        MindSync.open(
                            dir,
                            core,
                            JmdnsDiscovery(),
                            deviceName(),
                            System::currentTimeMillis,
                            appVersion(),
                        )
                    },
                    pickImage = ::pickImageFile,
                    pickFile = ::pickFileDialog,
                    pickFiles = ::pickFilesDialog,
                    saveFile = ::saveFileDialog,
                    chooseFolder = ::pickFolderDialog,
                    saveBackup = ::saveBackupDialog,
                    chooseBackup = ::chooseBackupDialog,
                    updates = updateNotices(),
                    memory = memory,
                    quickSwitch = quickSwitch,
                    backKey = backKey,
                    pdfKeys = pdfKeys,
                    brand = AppBrand(icon, appVersion()),
                    readerWindow = ReaderWindowHost { title, raise, onClose, content ->
                        ReaderWindow(title, raise, onClose, content)
                    },
                )
            }
        }
    }
}
