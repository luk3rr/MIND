/*
 * Filename: ReadingModeScreenshots.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.luk3rr.mind.ui.app.Section
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the reading mode in both themes; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class ReadingModeScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun ComposeUiTest.snap(target: File, name: String) {
        waitForIdle()
        Thread.sleep(500)
        waitForIdle()
        target.mkdirs()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(target, "$name.png"))
    }

    private fun shoot(name: String, theme: String, width: Int) {
        val target = folder ?: return
        runDesktopComposeUiTest(width, HEIGHT) {
            val memory = Prefs().apply { chosen["theme"] = theme }
            val core = ScriptedCore(ScriptedStudy(cards(1)), library = library(), reader = ScriptedReader())
            show(core, width = width, memory = memory)
            goTo(Section.BIBLIOTECA)
            waitForIdle()
            onNodeWithTag("open-material-1").performScrollTo()
            onNodeWithTag("open-material-1").performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("reader-area").fetchSemanticsNodes().size == 1 }
            snap(target, "$name-normal")
            onNodeWithTag("reading-enter").performClick()
            snap(target, "$name-leitura")
            onNodeWithTag("reader-area").performMouseInput { click(center) }
            snap(target, "$name-barra")
        }
    }

    @Test
    fun screens() {
        for (theme in listOf("DARK", "LIGHT")) {
            shoot("modo-pc-${theme.lowercase()}", theme, WIDE_PX)
            shoot("modo-estreito-${theme.lowercase()}", theme, NARROW_PX)
        }
    }

    private companion object {
        const val WIDE_PX = 1100
        const val NARROW_PX = 480
        const val HEIGHT = 700
    }
}
