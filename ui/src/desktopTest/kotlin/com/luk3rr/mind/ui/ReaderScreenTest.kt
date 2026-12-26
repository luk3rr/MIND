/*
 * Filename: ReaderScreenTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.ReaderHit
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.SessionMemory
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the device remembers, kept across two runs of the screen. */
private class ScrollPreference : SessionMemory {
    val saved = mutableMapOf<String, String>()

    override fun load(): LastPlace? = null

    override fun save(place: LastPlace) = Unit

    override fun preference(key: String): String? = saved[key]

    override fun savePreference(key: String, value: String?) {
        if (value == null) saved.remove(key) else saved[key] = value
    }
}

/** The most presses of j a test makes to reach the end of a page. */
private const val MOST_PRESSES = 12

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
        onNodeWithTag("open-material-${library.materials[0].id}").performScrollTo()
        click("open-material-${library.materials[0].id}")
    }

    private fun ComposeUiTest.shows(tag: String, text: String) {
        onNodeWithTag(tag).assertTextContains(text, substring = true)
    }

    private fun ComposeUiTest.positionShows(text: String) = onNodeWithTag("reader-position").fetchSemanticsNode().config
        .getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty().contains(text)

    private fun ComposeUiTest.settle() {
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    @Test
    fun onlyAPdfIsReadAndThePagesTurnAndAreScrollPreference() = runComposeUiTest {
        openLibrary()
        chooseFromMenu("more-material-${library.materials[1].id}", "details-${library.materials[1].id}")
        assertEquals(0, onAllNodesWithTag("details-read").fetchSemanticsNodes().size)
        click("details-close")
        click("open-material-${library.materials[0].id}")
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
        click("reader-more")
        click("reader-original")
        assertEquals("original:${library.materials[0].id}", library.calls.last())
    }

    @Test
    fun withoutAReaderOnTheDeviceNothingOffersToRead() = runComposeUiTest {
        reader.available = false
        chat.history += reply(1, "O que a membrana faz?")
        openLibrary()
        onNodeWithTag("more-material-${library.materials[0].id}").performClick()
        waitForIdle()
        assertEquals(0, onAllNodesWithTag("read-${library.materials[0].id}").fetchSemanticsNodes().size)
        goTo(Section.CHAT)
        waitForIdle()
        assertEquals(0, onAllNodesWithTag("see-pdf-chat-1-0").fetchSemanticsNodes().size)
    }

    private fun ComposeUiTest.press(key: Key, shift: Boolean = false) {
        onNodeWithTag("reader").performKeyInput {
            if (shift) withKeyDown(Key.ShiftLeft) { pressKey(key) } else pressKey(key)
        }
        waitForIdle()
        mainClock.advanceTimeBy(500)
        waitForIdle()
    }

    private fun ComposeUiTest.top(tag: String) = onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.y

    @Test
    fun jAndKScrollInsideThePageAndPassToTheNeighbourPageAtTheEnds() = runComposeUiTest {
        read()
        val before = top("reader-page-1")
        press(Key.J)
        assertTrue(top("reader-page-1") < before)
        press(Key.K)
        assertEquals(before, top("reader-page-1"), 1f)
        // How many presses reach the end depends on the room the area has, so press until the next page comes.
        repeat(MOST_PRESSES) {
            if (!positionShows("Página 2 de 3")) press(Key.J)
        }
        shows("reader-position", "Página 2 de 3")
        press(Key.K)
        shows("reader-position", "Página 1 de 3")
        assertTrue(top("reader-page-1") < before)
    }

    @Test
    fun theKeysOfVimTurnPagesAndGoToTheEnds() = runComposeUiTest {
        read()
        press(Key.L)
        shows("reader-position", "Página 2 de 3")
        press(Key.H)
        shows("reader-position", "Página 1 de 3")
        press(Key.G, shift = true)
        shows("reader-position", "Página 3 de 3")
        press(Key.G)
        shows("reader-position", "Página 3 de 3")
        press(Key.G)
        shows("reader-position", "Página 1 de 3")
    }

    @Test
    fun slashFocusesTheSearchAndNAndShiftNWalkThroughTheOccurrences() = runComposeUiTest {
        val box = PageBox(50.0, 50.0, 40.0, 15.0)
        reader.hits = listOf(ReaderHit(2, listOf(box)), ReaderHit(3, listOf(box)))
        read()
        press(Key.Slash)
        onNodeWithTag("reader-query").assertIsFocused()
        onNodeWithTag("reader-query").performTextReplacement("página")
        onNodeWithTag("reader-query").performImeAction()
        waitForIdle()
        shows("reader-hits", "1 de 2 ocorrências")
        press(Key.N)
        shows("reader-hits", "2 de 2 ocorrências")
        press(Key.N, shift = true)
        shows("reader-hits", "1 de 2 ocorrências")
    }

    @Test
    fun theLettersAreNotShortcutsWhileTextIsBeingTyped() = runComposeUiTest {
        read()
        onNodeWithTag("reader-query").performClick()
        onNodeWithTag("reader-query").performKeyInput {
            pressKey(Key.L)
            pressKey(Key.J)
            pressKey(Key.G)
        }
        onNodeWithTag("reader-query").performTextInput("jl")
        waitForIdle()
        shows("reader-position", "Página 1 de 3")
    }

    @Test
    fun theKeysOfVimScrollTheContinuousModeAndTheZoomKeepsThePointOnScreen() = runComposeUiTest {
        read()
        click("reader-mode")
        click("reader-mode-1")
        repeat(2) { press(Key.J) }
        val before = top("reader-page-1")
        assertTrue(before < 0f, "scrolled into the first page")
        click("reader-zoom-in")
        val after = top("reader-page-1")
        assertTrue(after < before, "zoomed in, the same point is further from the top: $before -> $after")
        assertTrue(after < 0f)
    }

    @Test
    fun changingTheModeKeepsWhereThePersonWas() = runComposeUiTest {
        read()
        press(Key.J)
        val before = top("reader-page-1")
        click("reader-mode")
        click("reader-mode-1")
        assertEquals(before, top("reader-page-1"), 2f)
        click("reader-mode")
        click("reader-mode-0")
        assertEquals(before, top("reader-page-1"), 2f)
    }

    @Test
    fun theChosenWayOfScrollingIsScrollPreferenceForTheNextPdf() {
        val memory = ScrollPreference()
        runComposeUiTest {
            show(core(), memory = memory)
            goTo(Section.BIBLIOTECA)
            waitForIdle()
            onNodeWithTag("open-material-${library.materials[0].id}").performScrollTo()
            click("open-material-${library.materials[0].id}")
            assertEquals(0, onAllNodesWithTag("reader-scroll").fetchSemanticsNodes().size)
            click("reader-mode")
            click("reader-mode-1")
        }
        runComposeUiTest {
            show(core(), memory = memory)
            goTo(Section.BIBLIOTECA)
            waitForIdle()
            onNodeWithTag("open-material-${library.materials[0].id}").performScrollTo()
            click("open-material-${library.materials[0].id}")
            onNodeWithTag("reader-scroll").assertIsDisplayed()
        }
    }

    @Test
    fun theListOfPagesShowsOnlyTheNumbersAndTheCurrentTabIsMarked() = runComposeUiTest {
        reader.contents = listOf(OutlineEntry("Começo", 1, 0))
        read()
        onNodeWithTag("reader-tab-outline").assertIsSelected()
        click("reader-tab-pages")
        onNodeWithTag("reader-tab-pages").assertIsSelected()
        onNodeWithTag("reader-page-link-2").assertTextContains("2")
        assertEquals(0, onAllNodesWithText("Página 2").fetchSemanticsNodes().size)
    }
}
