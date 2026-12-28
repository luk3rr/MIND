/*
 * Filename: SubjectHeaderTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.SessionMemory
import com.luk3rr.mind.ui.app.TextSize
import kotlin.test.Test
import kotlin.test.assertTrue

private const val WINDOW_HEIGHT = 1400
private const val LONG_NAME = "Desenvolvimento de Sistemas"

/** Phone, narrow window, tablet and a desktop with columns as narrow as they get, with letters normal and large. */
private val PLACES = listOf(384, 560, 800, 1000, 1280).flatMap { width ->
    listOf(Triple(width, TextSize.NORMAL, 1f), Triple(width, TextSize.LARGE, 1.3f))
}

private class LetterSize(private val text: TextSize) : SessionMemory {
    override fun load(): LastPlace? = null

    override fun save(place: LastPlace) = Unit

    override fun preference(key: String): String? = text.name.takeIf { key == "text-size" }

    override fun savePreference(key: String, value: String?) = Unit
}

/** The name of a subject has the header of its card to itself; what is secondary comes under it. */
@OptIn(ExperimentalTestApi::class)
class SubjectHeaderTest {
    private fun ComposeUiTest.bounds(tag: String) =
        onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun layoutOf(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.first()
    }

    private fun ComposeUiTest.titleLayout(): TextLayoutResult = layoutOf(
        onNode(
            hasText(LONG_NAME, substring = true) and hasAnyAncestor(hasTestTag("open-board-s1")),
            useUnmergedTree = true,
        ).fetchSemanticsNode(),
    )

    private fun ComposeUiTest.checkHeader(place: String) {
        val title = bounds("open-board-s1")
        val seen = bounds("seen-s1")
        val progress = bounds("progress-s1")
        assertTrue(seen.top >= title.bottom, "$place: 'seen' shares the row of the title")
        assertTrue(progress.top >= seen.bottom, "$place: the tasks are not under 'seen'")
        assertTrue(title.right <= bounds("subject-s1").right, "$place: the title leaves its card")

        val layout = titleLayout()
        val text = layout.layoutInput.text.text
        assertTrue(text.take(layout.getLineEnd(0)).length > "2. ".length, "$place: the number is alone on its line")
        for (line in 0 until layout.lineCount - 1) {
            val end = layout.getLineEnd(line)
            assertTrue(!(text[end - 1].isLetter() && text[end].isLetter()), "$place: a word is broken in '$text'")
        }
    }

    /** The name of the board is in one line while the screen can hold it in one, whatever the actions ask. */
    @Test
    fun theActionsOfABoardNeverSqueezeItsTitle() {
        PLACES.filter { (width) -> width >= 800 }.forEach { (width, size, font) ->
            runDesktopComposeUiTest(width, WINDOW_HEIGHT) {
                val planning = ScriptedPlanning("Português" to null, LONG_NAME to null)
                show(
                    ScriptedCore(ScriptedStudy(cards(1)), planning = planning),
                    width = width,
                    memory = LetterSize(size),
                    density = Density(1f, font),
                )
                goTo(Section.PLANO)
                waitForIdle()
                onNodeWithTag("open-board-s1").performClick()
                waitForIdle()
                val lines = layoutOf(onNodeWithTag(SCREEN_TITLE_TAG).fetchSemanticsNode()).lineCount
                assertTrue(lines == 1, "$width $size: the title of the board is in $lines lines")
            }
        }
    }

    @Test
    fun theTitleIsNeverSqueezedByWhatIsSecondary() {
        PLACES.forEach { (width, size, font) ->
            runDesktopComposeUiTest(width, WINDOW_HEIGHT) {
                val planning = ScriptedPlanning("Português" to null, LONG_NAME to null)
                show(
                    ScriptedCore(ScriptedStudy(cards(1)), planning = planning),
                    width = width,
                    memory = LetterSize(size),
                    density = Density(1f, font),
                )
                goTo(Section.PLANO)
                waitForIdle()
                checkHeader("$width $size open")
                onNodeWithTag("fold-s1").performClick()
                waitForIdle()
                checkHeader("$width $size folded")
            }
        }
    }
}
