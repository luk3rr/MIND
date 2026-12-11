/*
 * Filename: ReaderWindowTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.luk3rr.mind.ui.app.ReaderTarget
import com.luk3rr.mind.ui.app.ReaderWindowHost
import com.luk3rr.mind.ui.app.ReaderWindows
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

/** Stands for the windows of the desktop: remembers each one and draws it over the app. */
private class FakeWindows : ReaderWindowHost {
    var title = ""
    var raised = -1
    var close: (() -> Unit)? = null

    @Composable
    override fun Open(title: String, raise: Int, onClose: () -> Unit, content: @Composable () -> Unit) {
        this.title = title
        raised = raise
        close = onClose
        Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) { content() }
    }
}

@OptIn(ExperimentalTestApi::class)
class ReaderWindowTest {
    private val reader = ScriptedReader()
    private val windows = FakeWindows()

    private fun ComposeUiTest.openLibrary() {
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library(), reader = reader), readerWindow = windows)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
    }

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test
    fun aMaterialOpensInAWindowOfItsOwnAndOnlyOnce() = runComposeUiTest {
        openLibrary()
        onNodeWithTag("read-window-1").performScrollTo()
        click("read-window-1")
        onNodeWithTag("reader-position").assertTextContains("Página 1 de 3", substring = true)
        assertEquals(0, count("reader-back"))
        assertEquals(0, count("reader-new-window"))
        assertEquals("Apostila" to 0, windows.title to windows.raised)
        windows.close?.invoke()
        waitForIdle()
        assertEquals(0, count("reader"))
    }

    @Test
    fun aWindowOfItsOwnHasItsOwnReadingMode() = runComposeUiTest {
        openLibrary()
        onNodeWithTag("read-window-1").performScrollTo()
        click("read-window-1")
        click("reading-enter")
        assertEquals(0, count("reader-panel"))
        assertEquals(1, count("reading-page"))
        windows.close?.invoke()
        waitForIdle()
        // The reader inside the app is not touched by what the window did.
        onNodeWithTag("read-1").performScrollTo()
        click("read-1")
        assertEquals(1, count("reader-panel"))
    }

    @Test
    fun theReaderInsideTheAppCanAlsoOpenItsPageInAWindow() = runComposeUiTest {
        openLibrary()
        onNodeWithTag("read-1").performScrollTo()
        click("read-1")
        click("reader-next")
        click("reader-more")
        click("reader-new-window")
        // The PDF left the tabs for the window: only the window shows a reader.
        assertEquals(1, count("reader"))
        assertEquals(0, count("pdfs-open"))
        assertEquals("Apostila", windows.title)
    }

    @Test
    fun askingForAnOpenMaterialBringsItsWindowForwardAtThePageAsked() {
        val shown = ReaderWindows(ScriptedCore(ScriptedStudy(cards(1)), reader = reader), 1)
        shown.show(ReaderTarget(1))
        val first = shown.open.single()
        val model = first.model
        shown.show(ReaderTarget(1))
        assertEquals(1 to model, first.raised to first.model)
        shown.show(ReaderTarget(1, 2, "trecho"))
        assertEquals(ReaderTarget(1, 2, "trecho"), first.model.target)
        shown.show(ReaderTarget(2))
        assertEquals(2, shown.open.size)
        assertEquals(false, shown.anyFocused)
        first.focused = true
        assertEquals(true, shown.anyFocused)
        shown.close(first)
        assertEquals(2, shown.open.single().materialId)
    }
}
