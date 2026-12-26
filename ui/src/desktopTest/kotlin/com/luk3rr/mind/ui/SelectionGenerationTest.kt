/*
 * Filename: SelectionGenerationTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.AuthoredOrigin
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ItemSource
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.TextLine
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

private const val PAGE_RATIO = 842f / 595f
private const val QUOTE = "Primeira linha segunda linha"

@OptIn(ExperimentalTestApi::class)
class SelectionGenerationTest {
    private val selection = ScriptedSelection()
    private val authoring = ScriptedAuthoring()
    private val reader = ScriptedReader().apply {
        lines = listOf(TextLine(QUOTE, 50.0, 50.0, 140.0, 15.0))
    }

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    /** A control of the dialog, which may need scrolling to. */
    private fun ComposeUiTest.reach(tag: String) {
        onNodeWithTag(tag).performScrollTo()
        click(tag)
    }

    private fun ComposeUiTest.type(tag: String, text: String) {
        onNodeWithTag(tag).performScrollTo().performTextReplacement(text)
        waitForIdle()
    }

    private fun ComposeUiTest.openDialog() {
        show(
            ScriptedCore(
                ScriptedStudy(cards(1)),
                library = library(),
                authoring = authoring,
                reader = reader,
                selection = selection,
            ),
        )
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("open-material-1").performScrollTo()
        click("open-material-1")
        val page = rootOf("reader-page-1")
        val width = onNodeWithTag("reader-page-1").fetchSemanticsNode().size.width.toFloat()
        Mouse(this).drag(
            page + Offset(width * 0.05f, width * PAGE_RATIO * 0.04f),
            page + Offset(width * 0.5f, width * PAGE_RATIO * 0.11f),
        )
        waitForIdle()
        click("selection-generate")
    }

    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test
    fun theRequestSaysWhatThePersonChoseAndASavedDraftKeepsItsQuote() = runComposeUiTest {
        selection.drafts = listOf(cardSuggestion("O que diz a página?"), cardSuggestion("E depois?"))
        openDialog()
        onNodeWithTag("gen-estimate").assertTextContains("Custo estimado", substring = true)
        reach("gen-kind-question")
        reach("gen-type-certo_errado")
        reach("gen-kind-card")
        reach("gen-type-cloze")
        type("gen-quantity", "99")
        onNodeWithTag("gen-start").assertIsNotEnabled()
        type("gen-quantity", "2x")
        type("gen-subject", " Linhas ")
        type("gen-instructions", "só definições")
        click("gen-start")
        val sent = selection.asked.single()
        assertEquals(
            listOf("card", "cloze", 2, "Linhas", "só definições"),
            sent.run {
                listOf(kind, subtype, quantity, subject, instructions)
            },
        )
        assertEquals(1 to QUOTE, sent.page to sent.text)
        onNodeWithTag("gen-discarded").performScrollTo().assertTextContains("2 itens descartados", substring = true)

        reach("gen-save-1")
        val input = authoring.created.single()
        assertEquals(AuthoredOrigin.READER, input.origin)
        assertEquals(ItemSource(1, 1, QUOTE), input.source)
        assertEquals("Biologia", input.topic)
        assertEquals(0, count("gen-save-1"))

        reach("gen-discard-2")
        assertEquals(0, count("gen-row-2"))
        // Asking again adds only what is not on the list yet.
        selection.drafts = listOf(cardSuggestion("o que DIZ a   página?"), cardSuggestion("Terceira?"))
        click("gen-start")
        assertEquals(1, count("gen-row-1"))
        assertEquals(1, count("gen-row-3"))
        assertEquals(0, count("gen-row-4"))
        click("gen-close")
        assertEquals(0, count("gen-start"))
    }

    @Test
    fun escDoesNotThrowAwayTheDraftsNorMoveTheScreenUnderThem() = runComposeUiTest {
        openDialog()
        with(shownBack) { press() }
        onNodeWithTag("gen-close").assertExists()
        onNodeWithTag("reader-page-1").assertExists()
    }

    @Test
    fun aDraftCanBeAdjustedInTheFormBeforeItIsSaved() = runComposeUiTest {
        selection.drafts = listOf(questionSuggestion("Qual é a primeira linha?"), cardSuggestion("Rascunho?"))
        openDialog()
        click("gen-start")
        reach("gen-edit-1")
        onNodeWithTag("novo-statement").assertTextContains("Qual é a primeira linha?")
        type("novo-statement", "Qual é a linha?")
        click("novo-save")
        val question = authoring.created.single().draft as QuestionDraft
        assertEquals("Qual é a linha?" to "B", question.statement to question.answer)
        assertEquals(0, count("gen-edit-1"))
        onNodeWithText("Qual é a linha?").assertExists()

        reach("gen-edit-2")
        click("novo-save")
        assertEquals("Rascunho?", (authoring.created.last().draft as CardDraft).front)
        assertEquals(ItemSource(1, 1, QUOTE), authoring.created.last().source)
    }

    @Test
    fun aRefusalIsToldAndAnEmptyAnswerToo() = runComposeUiTest {
        selection.refusal = fail(ErrorCode.CONSENT_REQUIRED, "Aceite o envio nas Configurações.")
        openDialog()
        click("gen-start")
        onNodeWithTag("gen-problem").performScrollTo().assertTextContains("Aceite o envio", substring = true)
        selection.refusal = null
        click("gen-start")
        onNodeWithTag("gen-none").assertExists()
    }
}
