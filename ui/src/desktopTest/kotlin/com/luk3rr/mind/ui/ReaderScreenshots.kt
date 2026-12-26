/*
 * Filename: ReaderScreenshots.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.ReaderHit
import com.luk3rr.mind.core.contract.TextLine
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.SessionMemory
import com.luk3rr.mind.ui.app.ThemeChoice
import com.luk3rr.mind.ui.theme.MindTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** A device that remembers only which theme to draw, so the pictures come out in the theme they are named for. */
private class ThemeOnly(private val dark: Boolean) : SessionMemory {
    override fun load(): LastPlace? = null

    override fun save(place: LastPlace) = Unit

    override fun preference(key: String): String? =
        if (key == "theme") (if (dark) ThemeChoice.DARK else ThemeChoice.LIGHT).name else null
}

/** Pictures of the reader, inside the app; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class ReaderScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun core() = ScriptedCore(
        ScriptedStudy(cards(1)),
        library = library(),
        authoring = ScriptedAuthoring(),
        selection = ScriptedSelection().apply {
            drafts = listOf(cardSuggestion("O que a membrana controla?"), questionSuggestion("O que passa?"))
        },
        reader = ScriptedReader().apply {
            hits = listOf(ReaderHit(1, listOf(PageBox(94.0, 50.0, 33.0, 15.0))))
            lines = listOf(TextLine("A membrana controla a passagem.", 50.0, 50.0, 200.0, 15.0))
        },
    )

    private fun shoot(
        name: String,
        dark: Boolean,
        width: Int,
        height: Int,
        marked: Boolean = false,
        asked: Boolean = false,
        area: Boolean = false,
        help: Boolean = false,
    ) {
        val target = folder ?: return
        runComposeUiTest {
            val core = core()
            setContent {
                MindTheme(darkTheme = dark) {
                    Surface(Modifier.width(width.dp).height(height.dp), color = MaterialTheme.colorScheme.background) {
                        MindApp({ core }, "/data", { NOW }, { 0 }, true, memory = ThemeOnly(dark))
                    }
                }
            }
            onNodeWithText("Abrir").performClick()
            onNodeWithTag("open-1").performClick()
            waitForIdle()
            goTo(Section.BIBLIOTECA)
            waitForIdle()
            onNodeWithTag("open-material-1").performScrollTo().performClick()
            waitForIdle()
            onNodeWithTag("reader-query").performTextReplacement("página")
            onNodeWithTag("reader-query").performImeAction()
            mainClock.advanceTimeBy(400)
            waitForIdle()
            if (marked) mark()
            if (area) markArea()
            if (help) showHelp()
            if (asked) {
                onNodeWithTag("selection-generate").performClick()
                waitForIdle()
                onNodeWithTag("gen-start").performClick()
                waitForIdle()
                onNodeWithTag("gen-row-1").performScrollTo()
                waitForIdle()
            }
            target.mkdirs()
            ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(target, "$name.png"))
        }
    }

    private fun ComposeUiTest.mark() {
        val page = rootOf("reader-page-1")
        val width = onNodeWithTag("reader-page-1").fetchSemanticsNode().size.width.toFloat()
        Mouse(this).drag(page + Offset(width * 0.05f, width * 0.05f), page + Offset(width * 0.55f, width * 0.15f))
        waitForIdle()
    }

    private fun ComposeUiTest.showHelp() {
        mainClock.autoAdvance = false
        onNodeWithTag("reader-help").performMouseInput { moveTo(center) }
        repeat(20) { mainClock.advanceTimeBy(100) }
    }

    private fun ComposeUiTest.markArea() {
        val page = rootOf("reader-page-1")
        val width = onNodeWithTag("reader-page-1").fetchSemanticsNode().size.width.toFloat()
        Mouse(this, alt = true).drag(
            page + Offset(width * 0.1f, width * 0.1f),
            page + Offset(width * 0.6f, width * 0.3f),
        )
        waitForIdle()
    }

    @Test
    fun screens() {
        shoot("reader-1-desktop-escuro", true, 1000, 900)
        shoot("reader-1b-desktop-claro", false, 1000, 900)
        shoot("reader-2-estreito-claro", false, 800, 1000)
        shoot("reader-3-trecho-marcado", true, 1000, 900, marked = true)
        shoot("reader-3b-trecho-claro", false, 1000, 900, marked = true)
        shoot("reader-4-gerar-do-trecho", true, 1000, 900, marked = true, asked = true)
        shoot("reader-6-ajuda-escuro", true, 1000, 900, help = true)
        shoot("reader-6b-ajuda-claro", false, 1000, 900, help = true)
        shoot("reader-5-area-escuro", true, 1000, 900, area = true)
        shoot("reader-5b-area-claro", false, 1000, 900, area = true)
    }
}
