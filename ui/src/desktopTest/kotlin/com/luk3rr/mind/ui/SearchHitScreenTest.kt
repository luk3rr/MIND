/*
 * Filename: SearchHitScreenTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.SearchHit
import com.luk3rr.mind.ui.app.Section
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** A tablet held upright, in dp. */
private const val TABLET_WIDTH = 800

/** Lines enough for a chunk to be taller than the window. */
private const val TALL_CHUNK_LINES = 80

/** Where "Ver trecho" and "Ver no PDF" take the person. */
@Suppress("TooManyFunctions") // one test for each way to a passage
@OptIn(ExperimentalTestApi::class)
class SearchHitScreenTest {
    private val reader = ScriptedReader()
    private val chat = ScriptedChat()
    private val library = library().apply {
        val found = chunks.getValue(1)
        found[2] = found[2].copy(text = "linha\n".repeat(TALL_CHUNK_LINES))
        hits = listOf(SearchHit(14, 1, "Biologia celular", 3, "A célula", "Texto do trecho 4", 1.9))
    }

    private fun asText() {
        library.materials[0] = library.materials[0].copy(kind = "md")
    }

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.start(width: Int = 1000) {
        show(
            ScriptedCore(ScriptedStudy(cards(1)), library = library, chat = chat, reader = reader),
            width,
            keyboardHints = width != TABLET_WIDTH,
        )
    }

    private fun ComposeUiTest.search(width: Int = 1000) {
        start(width)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("library-query").performTextReplacement("trecho")
        click("library-search")
        onNodeWithTag("open-hit-14").performScrollTo()
    }

    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun ComposeUiTest.opensThePdf(width: Int) {
        search(width)
        onNodeWithTag("see-pdf-hit-14").performScrollTo()
        click("see-pdf-hit-14")
        onNodeWithTag("reader-position").assertTextContains("Página 3 de 3", substring = true)
        assertEquals(listOf(3 to "Texto do trecho 4"), reader.located)
        onNodeWithTag("reader-cited").assertIsDisplayed()
        click("reader-back")
        onNodeWithTag("open-hit-14").assertExists()
    }

    private fun ComposeUiTest.opensTheFocusedChunk(width: Int) {
        search(width)
        click("open-hit-14")
        onNodeWithTag("chunk-14").assertIsDisplayed().assertIsSelected()
        assertEquals(emptyList(), reader.located)
    }

    @Test
    fun aHitOfAPdfOpensItsPageWithThePassageMarked() = runComposeUiTest { opensThePdf(1000) }

    @Test
    fun onTheTabletAHitOfAPdfOpensItsPageToo() = runComposeUiTest { opensThePdf(TABLET_WIDTH) }

    @Test
    fun aHitOfATextMaterialScrollsToTheFoundChunk() = runComposeUiTest {
        asText()
        opensTheFocusedChunk(1000)
    }

    @Test
    fun onTheTabletAHitOfATextMaterialScrollsToTheFoundChunkToo() = runComposeUiTest {
        asText()
        opensTheFocusedChunk(TABLET_WIDTH)
    }

    @Test
    fun aHitOfAPdfAlsoShowsTheFoundChunk() = runComposeUiTest { opensTheFocusedChunk(1000) }

    @Test
    fun aHitOfATextMaterialOffersNoPdf() = runComposeUiTest {
        asText()
        search()
        assertEquals(0, count("see-pdf-hit-14"))
    }

    @Test
    fun aPdfWhoseFileIsNotHereOffersOnlyTheChunk() = runComposeUiTest {
        library.missing = listOf(1)
        search()
        assertEquals(0, count("see-pdf-hit-14"))
        click("open-hit-14")
        onNodeWithTag("chunk-14").assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun withoutAReaderAHitOffersOnlyTheChunk() = runComposeUiTest {
        reader.available = false
        search()
        assertEquals(0, count("see-pdf-hit-14"))
    }

    @Test
    fun aCardShowsTheChunkHoldingItsQuoteAndTheStudyGoesOn() = runComposeUiTest {
        val source = Json.parseToJsonElement("""{"materialId":1,"page":4,"quote":"Texto do  trecho 4"}""")
        val study = ScriptedStudy(listOf(cardOf(7).copy(pdfSource = source)))
        show(ScriptedCore(study, library = library, reader = reader))
        click("study-now")
        click("reveal")
        onNodeWithTag("see-chunk-card").performScrollTo()
        click("see-chunk-card")
        onNodeWithTag("chunk-14").assertIsDisplayed().assertIsSelected()
        goTo(Section.ESTUDAR)
        waitForIdle()
        onNodeWithTag("rate-3").assertExists()
    }

    @Test
    fun theChunkACitationOpensIsInViewToo() = runComposeUiTest {
        // The scripted citation is of chunk 13; the tall one before it pushes it out of view.
        val found = library.chunks.getValue(1)
        found[2] = found[2].copy(text = "Texto do trecho 3")
        found.add(2, chunk(16, 6).copy(text = "linha\n".repeat(TALL_CHUNK_LINES)))
        chat.history += reply(1, "O que a membrana faz?")
        start()
        goTo(Section.CHAT)
        waitForIdle()
        onNodeWithTag("chat-source-1-0").performScrollTo()
        click("chat-source-1-0")
        onNodeWithTag("chunk-13").assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun theListOpenedFromTheLibraryMarksNoChunk() = runComposeUiTest {
        start()
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        chooseFromMenu("more-material-1", "chunks-1")
        waitForIdle()
        onNodeWithTag("chunk-11").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
    }
}
