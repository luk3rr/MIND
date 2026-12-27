/*
 * Filename: ItemActionsTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.FeedbackMode
import com.luk3rr.mind.core.contract.PracticeSettingsInfo
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val ANSWERS = listOf("reveal", "rate-1", "rate-2", "rate-3", "rate-4", "answer", "next", "skip", "previous")

/** Fixing the item on the screen while studying and practicing. */
@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class ItemActionsTest {
    private val review = ScriptedReview(
        items = mutableListOf(
            reviewItem(7, "Pergunta 7", "Resposta 7", status = "approved"),
            reviewItem(
                1,
                "Enunciado 1?",
                "Comentário",
                status = "approved",
                kind = "question",
                subtype = "multipla_escolha",
                options = OPTIONS,
                answer = "A",
            ),
        ),
    )

    private fun core(practice: ScriptedPractice = ScriptedPractice(listOf(1, 2)), readOnly: Boolean = false) =
        ScriptedCore(ScriptedStudy(cards(7)), practice = practice, review = review, readOnly = readOnly)

    private fun ComposeUiTest.tap(tag: String) {
        val node = onNodeWithTag(tag)
        // The answers are fixed under the content, outside what scrolls.
        if (tag !in ANSWERS) node.performScrollTo()
        node.performClick()
        waitForIdle()
    }

    /** A button of a dialog, which is in no screen that scrolls. */
    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.study(core: ScriptedCore) {
        show(core)
        tap("study-now")
    }

    private fun ComposeUiTest.answerAQuestion(core: ScriptedCore) {
        show(core)
        goTo(Section.PRATICAR)
        waitForIdle()
        tap("option-B")
        tap("answer")
    }

    @Test
    fun aCardIsFixedOnceItsAnswerIsShownAndComesBackAsAQuestion() = runComposeUiTest {
        study(core())
        onNodeWithTag("item-edit").assertDoesNotExist()
        tap("reveal")

        tap("item-edit")
        onNodeWithTag("edit-front").performTextReplacement("")
        press("edit-save")
        onNodeWithTag("edit-error").assertTextContains("A frente do card não pode ficar vazia.")
        onNodeWithTag("edit-front").performTextReplacement("Pergunta corrigida")
        press("edit-save")

        assertEquals("Pergunta corrigida", review.items.first().front)
        onNodeWithTag("reveal").assertIsDisplayed()
    }

    @Test
    fun aCardIsDiscardedOnlyOnceItIsConfirmed() = runComposeUiTest {
        study(core())
        tap("reveal")
        tap("item-discard")
        onNodeWithTag("discard-text").assertTextContains("Ele sai do estudo", substring = true)
        press("discard-cancel")
        assertTrue(review.calls.isEmpty())
        onNodeWithTag("discard-text").assertDoesNotExist()

        tap("item-discard")
        escCloses("discard-confirm")
        assertTrue(review.calls.isEmpty())

        tap("item-discard")
        press("discard-confirm")

        assertEquals(listOf("discardApproved:7"), review.calls)
    }

    @Test
    fun escClosesTheEditorOfAnItemBeingStudied() = runComposeUiTest {
        study(core())
        tap("reveal")
        tap("item-edit")
        escCloses("edit-save")
        assertTrue(review.calls.isEmpty())
    }

    @Test
    fun aFolderThatCannotBeWrittenOffersNeither() = runComposeUiTest {
        study(core(readOnly = true))
        tap("reveal")
        onNodeWithTag("item-edit").assertDoesNotExist()
        onNodeWithTag("item-discard").assertDoesNotExist()
    }

    @Test
    fun anAnsweredQuestionIsFixedInPlaceOrDiscardedForTheNextOne() = runComposeUiTest {
        val practice = ScriptedPractice(listOf(1, 2))
        answerAQuestion(core(practice))

        tap("item-edit")
        onNodeWithTag("edit-front").performTextReplacement("Enunciado corrigido?")
        press("edit-save")
        onNodeWithText("Enunciado corrigido?").assertExists()

        tap("item-discard")
        onNodeWithText("Descartar esta questão?").assertExists()
        press("discard-confirm")
        assertEquals("discardApproved:1", review.calls.last())
        assertEquals(listOf(emptyList(), emptyList()), practice.requests.map { it.exclude.orEmpty() })
        onNodeWithTag("position").assertTextContains("Questão 1 de 1", substring = true)
    }

    @Test
    fun aQuestionWhoseCorrectionWaitsIsNotOfferedForEditing() = runComposeUiTest {
        val practice = ScriptedPractice(listOf(1), PracticeSettingsInfo(FeedbackMode.BLOCK, false, false))
        answerAQuestion(core(practice))

        onNodeWithTag("item-edit").assertDoesNotExist()
    }

    @Test
    fun theModelHelpsToFixAnItemAndOnlyWhatIsTakenChanges() = runComposeUiTest {
        val assist = ScriptedAssist(CardDraft(CardSubtype.QA, "Pergunta melhor", "Resposta melhor"))
        study(
            ScriptedCore(
                ScriptedStudy(cards(7)),
                practice = ScriptedPractice(listOf(1)),
                review = review,
                assist = assist,
            ),
        )
        tap("reveal")
        tap("item-edit")

        onNodeWithTag("edit-assist").performScrollTo().performClick()
        onNodeWithTag("edit-assist-improve").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("edit-use-field-back").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("edit-use-field-back").assertDoesNotExist()
        onNodeWithTag("edit-discard").performScrollTo().performClick()
        press("edit-save")

        assertEquals("Pergunta 7", review.items.first().front)
        assertEquals("Resposta melhor", review.items.first().back)
    }
}
