/*
 * Filename: ReaderScreenTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.ReaderHit
import com.luk3rr.mind.ui.app.Section
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("TooManyFunctions") // one test for each thing the person does in the reader
@OptIn(ExperimentalTestApi::class)
class ReaderScreenTest {
    private val reader = ScriptedReader()
    private val library = library().apply { materials[1] = materials[1].copy(kind = "md") }
    private val chat = ScriptedChat()

    private fun core(readOnly: Boolean = false) =
        ScriptedCore(ScriptedStudy(cards(1)), readOnly = readOnly, library = library, chat = chat, reader = reader)

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.openLibrary(readOnly: Boolean = false) {
        show(core(readOnly))
        goTo(Section.BIBLIOTECA)
        waitForIdle()
    }

    private fun ComposeUiTest.read(readOnly: Boolean = false) {
        openLibrary(readOnly)
        onNodeWithTag("read-${library.materials[0].id}").performScrollTo()
        click("read-${library.materials[0].id}")
    }

    private fun ComposeUiTest.shows(tag: String, text: String) {
        onNodeWithTag(tag).assertTextContains(text, substring = true)
    }

    private fun ComposeUiTest.settle() {
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    @Test
    fun onlyAPdfIsReadAndThePagesTurnAndAreRemembered() = runComposeUiTest {
        openLibrary()
        assertEquals(1, onAllNodesWithTag("read-${library.materials[0].id}").fetchSemanticsNodes().size)
        assertEquals(0, onAllNodesWithTag("read-${library.materials[1].id}").fetchSemanticsNodes().size)
        click("read-${library.materials[0].id}")
        shows("reader-position", "Página 1 de 3")
        onNodeWithTag("reader-image-1").assertExists()
        onNodeWithTag("reader-prev").assertIsNotEnabled()
        click("reader-next")
        shows("reader-position", "Página 2 de 3")
        settle()
        assertEquals(2, reader.saved.last())
        onNodeWithTag("reader-page-field").performTextReplacement("9")
        onNodeWithTag("reader-page-field").performImeAction()
        waitForIdle()
        shows("reader-position", "Página 3 de 3")
        onNodeWithTag("reader-next").assertIsNotEnabled()
        click("reader-prev")
        shows("reader-position", "Página 2 de 3")
        click("reader-back")
        onNodeWithTag("library-query").assertExists()
    }

    @Test
    fun itOpensWhereThePersonStoppedAndAReadOnlySessionSavesNothing() = runComposeUiTest {
        reader.lastPage = 3
        read(readOnly = true)
        shows("reader-position", "Página 3 de 3")
        settle()
        assertEquals(emptyList(), reader.saved)
    }

    @Test
    fun theZoomStepsByQuartersAndGoesBackToTheWidth() = runComposeUiTest {
        read()
        onNodeWithTag("reader-fit").assertIsNotEnabled()
        click("reader-zoom-out")
        val smaller = reader.drawn.last().second
        click("reader-zoom-in")
        assertTrue(reader.drawn.last().second > smaller)
        click("reader-fit")
        onNodeWithTag("reader-fit").assertIsNotEnabled()
    }

    @Test
    fun theKeysTurnThePageAndZoom() = runComposeUiTest {
        read()
        onNodeWithTag("reader").performKeyInput { pressKey(Key.DirectionRight) }
        waitForIdle()
        shows("reader-position", "Página 2 de 3")
        onNodeWithTag("reader").performKeyInput {
            pressKey(Key.PageDown)
            pressKey(Key.DirectionLeft)
            pressKey(Key.PageUp)
        }
        waitForIdle()
        shows("reader-position", "Página 1 de 3")
        onNodeWithTag("reader").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Minus) } }
        waitForIdle()
        onNodeWithTag("reader-fit").assertExists()
        onNodeWithTag("reader").performKeyInput {
            withKeyDown(Key.CtrlLeft) {
                pressKey(Key.Equals)
                pressKey(Key.Zero)
                pressKey(Key.F)
            }
        }
        waitForIdle()
        onNodeWithTag("reader-fit").assertIsNotEnabled()
    }

    @Test
    fun aSearchGoesThroughTheOccurrences() = runComposeUiTest {
        val box = PageBox(50.0, 50.0, 40.0, 15.0)
        read()
        onNodeWithTag("reader-query").performTextReplacement("nada")
        click("reader-search")
        shows("reader-hits", "Nenhuma ocorrência")
        reader.hits = listOf(ReaderHit(2, listOf(box)), ReaderHit(3, listOf(box, box)))
        onNodeWithTag("reader-query").performTextReplacement(" página ")
        onNodeWithTag("reader-query").performImeAction()
        waitForIdle()
        assertEquals(listOf("nada", "página"), reader.searched)
        shows("reader-hits", "1 de 2 ocorrências")
        shows("reader-position", "Página 2 de 3")
        click("reader-hit-next")
        shows("reader-position", "Página 3 de 3")
        assertEquals(2, onAllNodesWithTag("reader-mark").fetchSemanticsNodes().size)
        click("reader-hit-next")
        shows("reader-hits", "1 de 2 ocorrências")
        click("reader-hit-prev")
        shows("reader-hits", "2 de 2 ocorrências")
    }

    @Test
    fun theContinuousModeShowsThePagesOneAfterTheOther() = runComposeUiTest {
        read()
        click("reader-mode")
        click("reader-mode-1")
        onNodeWithTag("reader-scroll").assertIsDisplayed()
        click("reader-next")
        click("reader-next")
        shows("reader-position", "Página 3 de 3")
        onNodeWithTag("reader-page-3").assertIsDisplayed()
        click("reader-mode")
        click("reader-mode-0")
        onNodeWithTag("reader-page-3").assertIsDisplayed()
    }

    @Test
    fun theTableOfContentsLeadsToItsPagesAndThePanelCanBeHidden() = runComposeUiTest {
        reader.contents = listOf(OutlineEntry("Começo", 1, 0), OutlineEntry("Membranas", 3, 1))
        read()
        onNodeWithTag("reader-outline-0").assertIsSelected()
        click("reader-outline-1")
        shows("reader-position", "Página 3 de 3")
        onNodeWithTag("reader-outline-1").assertIsSelected()
        click("reader-tab-pages")
        click("reader-page-link-2")
        shows("reader-position", "Página 2 de 3")
        click("reader-panel")
        onNodeWithTag("reader-side").assertDoesNotExist()
        click("reader-panel")
        onNodeWithTag("reader-side").assertExists()
    }

    @Test
    fun aPdfWithoutATableOfContentsStartsOnTheListOfPages() = runComposeUiTest {
        read()
        onNodeWithTag("reader-page-link-1").assertIsSelected()
        click("reader-tab-outline")
        onNodeWithTag("reader-no-outline").assertExists()
    }

    @Test
    fun aCitationOpensItsPageWithThePassageMarked() = runComposeUiTest {
        chat.history += reply(1, "O que a membrana faz?")
        show(core())
        goTo(Section.CHAT)
        waitForIdle()
        onNodeWithTag("see-pdf-chat-1-0").performScrollTo()
        click("see-pdf-chat-1-0")
        shows("reader-position", "Página 3 de 3")
        assertEquals(listOf(3 to "Texto do trecho 3"), reader.located)
        onNodeWithTag("reader-cited").assertIsDisplayed()
        click("reader-back")
        onNodeWithTag("chat-question").assertExists()
    }

    @Test
    fun aCardOfAPdfOpensItsPageAndTheStudyGoesOnAfterwards() = runComposeUiTest {
        val source = Json.parseToJsonElement("""{"materialId":1,"page":2,"quote":"Primeira página"}""")
        val study = ScriptedStudy(listOf(cardOf(7).copy(pdfSource = source)))
        show(ScriptedCore(study, library = library, reader = reader))
        click("study-now")
        click("reveal")
        onNodeWithTag("see-pdf-card").performScrollTo()
        click("see-pdf-card")
        shows("reader-position", "Página 2 de 3")
        click("reader-back")
        onNodeWithTag("rate-3").assertExists()
    }

    @Test
    fun aPdfThatCannotBeOpenedSaysWhyAndCanGoToTheSystem() = runComposeUiTest {
        reader.failure = "O PDF está protegido por senha."
        read()
        onNodeWithText("O PDF está protegido por senha.").assertIsDisplayed()
        click("reader-original")
        assertEquals("original:${library.materials[0].id}", library.calls.last())
    }

    @Test
    fun withoutAReaderOnTheDeviceNothingOffersToRead() = runComposeUiTest {
        reader.available = false
        chat.history += reply(1, "O que a membrana faz?")
        openLibrary()
        assertEquals(0, onAllNodesWithTag("read-${library.materials[0].id}").fetchSemanticsNodes().size)
        goTo(Section.CHAT)
        waitForIdle()
        assertEquals(0, onAllNodesWithTag("see-pdf-chat-1-0").fetchSemanticsNodes().size)
    }
}
