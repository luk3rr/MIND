/*
 * Filename: PdfTabsScreenshots.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.luk3rr.mind.ui.app.Section
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the open PDFs in both themes; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class PdfTabsScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.snap(target: File, name: String) {
        waitForIdle()
        Thread.sleep(500)
        waitForIdle()
        target.mkdirs()
        // A menu that is open is a root of its own, drawn over the first one.
        val roots = onAllNodes(isRoot())
        val last = roots.fetchSemanticsNodes().lastIndex
        for (at in 0..last) {
            val suffix = if (at == 0) "" else "-menu"
            ImageIO.write(roots[at].captureToImage().toAwtImage(), "png", File(target, "$name$suffix.png"))
        }
    }

    private fun shoot(name: String, theme: String, width: Int) {
        val target = folder ?: return
        runDesktopComposeUiTest(width, HEIGHT) {
            val memory = Prefs().apply { chosen["theme"] = theme }
            val core = ScriptedCore(ScriptedStudy(cards(1)), library = library(), reader = ScriptedReader())
            show(core, width = width, memory = memory)
            goTo(Section.BIBLIOTECA)
            waitForIdle()
            for (material in 1..2) {
                onNodeWithTag("open-material-$material").performScrollTo()
                click("open-material-$material")
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("reader-area").fetchSemanticsNodes().size == 1 }
                if (material == 1) click("reader-back")
            }
            snap(target, "$name-leitor")
            click("pdfs-open")
            snap(target, "$name-lista")
        }
    }

    @Test
    fun screens() {
        for (theme in listOf("DARK", "LIGHT")) {
            shoot("pdfs-pc-${theme.lowercase()}", theme, WIDE_PX)
            shoot("pdfs-estreito-${theme.lowercase()}", theme, NARROW_PX)
        }
    }

    private companion object {
        const val WIDE_PX = 1100
        const val NARROW_PX = 480
        const val HEIGHT = 700
    }
}
