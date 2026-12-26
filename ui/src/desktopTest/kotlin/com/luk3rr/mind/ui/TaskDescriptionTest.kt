/*
 * Filename: TaskDescriptionTest.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TaskDescriptionTest {
    private fun ComposeUiTest.openBoard(description: String? = null): ScriptedPlanning {
        val planning = ScriptedPlanning("Álgebra" to null)
        description?.let {
            runBlocking { planning.createTask(TaskDraft("s0", "s0-l0", "um", description = it)) }
        }
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), width = 1100)
        goTo(Section.PLANO)
        waitForIdle()
        press("band-s0")
        return planning
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.assertRendered(text: String) {
        onNode(
            hasText(text, substring = true) and hasAnyAncestor(hasTestTag("task-description-rendered")),
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test
    fun aDescriptionOpensRenderedAndItsTextIsOneButtonAway() = runComposeUiTest {
        openBoard("# Plano\n\n**forte**")
        press("task-t0")

        onNodeWithTag("task-description-mode-rendered").assertIsSelected()
        onNodeWithTag("task-description").assertDoesNotExist()
        assertRendered("Plano")
        assertRendered("forte")
        onNodeWithText("**forte**", substring = true).assertDoesNotExist()

        onNodeWithTag("task-description-mode-raw").performScrollTo()
        press("task-description-mode-raw")
        onNodeWithText("**forte**", substring = true).assertExists()
        onNodeWithTag("task-description-rendered").assertDoesNotExist()
    }

    @Test
    fun aNewTaskOpensAsTextAndShowsWhatWasTypedBeforeItIsSaved() = runComposeUiTest {
        val planning = openBoard()
        press("board-new-task")
        onNodeWithTag("task-description-mode-raw").assertIsSelected()
        onNodeWithTag("task-title").performTextInput("um")
        onNodeWithTag("task-description").performScrollTo().performTextInput("- [x] *feito*")

        onNodeWithTag("task-description-mode-rendered").performScrollTo()
        press("task-description-mode-rendered")
        assertRendered("feito")
        press("task-save")
        assertEquals("- [x] *feito*", planning.saved?.description)
    }

    @Test
    fun theDialogTakesTheWindowAndTheDescriptionIsDraggedTaller() = runComposeUiTest {
        openBoard("um")
        press("task-t0")
        val narrow = width("task-window")
        press("task-expand")
        assertTrue(width("task-window") > narrow)
        press("task-expand")
        assertEquals(narrow, width("task-window"))

        for (mode in listOf("rendered", "raw")) {
            onNodeWithTag("task-description-mode-$mode").performScrollTo()
            press("task-description-mode-$mode")
            val tag = if (mode == "raw") "task-description" else "task-description-rendered"
            val before = height(tag)
            onNodeWithTag("task-description-resize").performScrollTo().performTouchInput {
                swipeDown(startY = centerY, endY = centerY + 150f)
            }
            waitForIdle()
            assertTrue(height(tag) > before + 50f, "$mode: ${height(tag)} after $before")
        }
    }

    private fun ComposeUiTest.width(tag: String) = onNodeWithTag(tag).fetchSemanticsNode().size.width

    private fun ComposeUiTest.height(tag: String) = onNodeWithTag(tag).fetchSemanticsNode().size.height

    @Test
    fun onlyAWebAddressIsHandedToTheSystem() = runComposeUiTest {
        val opened = mutableListOf<String>()
        val handler = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                CardMarkdown("[site](https://example.org)")
            }
        }
        onNodeWithText("site", substring = true).performTouchInput { click(centerLeft + percentOffset(0.01f, 0f)) }
        waitForIdle()

        assertEquals(listOf("https://example.org"), opened)
        assertTrue(isWebLink("mailto:a@example.org"))
        assertFalse(isWebLink("file:///etc/passwd"))
        assertFalse(isWebLink("javascript:alert(1)"))
    }
}
