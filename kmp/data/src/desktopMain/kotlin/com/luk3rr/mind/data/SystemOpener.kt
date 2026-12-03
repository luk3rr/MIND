/*
 * Filename: SystemOpener.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.LinkOpener
import com.luk3rr.mind.core.library.FileOpener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit

private const val ANSWER_SECONDS = 5L

/**
 * Runs a command that opens a file. Some openers only return when the application is closed, so one that is still
 * running after a while has opened it.
 */
internal fun runOpener(command: List<String>): Boolean {
    val process = ProcessBuilder(command)
        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
        .redirectError(ProcessBuilder.Redirect.DISCARD)
        .start()
    return !process.waitFor(ANSWER_SECONDS, TimeUnit.SECONDS) || process.exitValue() == 0
}

private fun openFile(path: String) {
    // The desktop API of Java does not open files on most Linux desktops.
    if (System.getProperty("os.name").startsWith("Linux")) {
        check(runOpener(listOf("xdg-open", path))) { "xdg-open refused the file" }
    } else {
        Desktop.getDesktop().open(File(path))
    }
}

internal actual fun systemOpener(): FileOpener? = FileOpener { path ->
    withContext(Dispatchers.IO) { runCatching { openFile(path) }.isSuccess }
}

private fun openPage(url: String) {
    if (System.getProperty("os.name").startsWith("Linux")) {
        check(runOpener(listOf("xdg-open", url))) { "xdg-open refused the page" }
    } else {
        Desktop.getDesktop().browse(URI(url))
    }
}

internal actual fun linkOpener(): LinkOpener? = LinkOpener { url ->
    withContext(Dispatchers.IO) { runCatching { openPage(url) }.isSuccess }
}
