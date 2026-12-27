/*
 * Filename: RevisaoScreensTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("TooManyFunctions")
@OptIn(ExperimentalTestApi::class)
class RevisaoScreensTest {
    private fun androidx.compose.ui.test.ComposeUiTest.open(
        review: ScriptedReview,
        readOnly: Boolean = false,
        runId: Int? = null,
    ) {
        show(ScriptedCore(ScriptedStudy(cards(1)), readOnly = readOnly, review = review))
        goTo(Section.REVISAO)
        waitForIdle()
        if (runId != null) {
            onNodeWithTag("open-run-$runId").performClick()
            waitForIdle()
        }
    }

    @Test
    fun theGenerationsAreListedNewestFirstWithWhatIsLeftToReview() = runTallUiTest {
        open(review())
        onNodeWithText("Geração 3 · Cards · pergunta e resposta").assertIsDisplayed()
        onNodeWithTag("pending-1").assertTextContains("3 para revisar")
        onNodeWithTag("pending-3").assertTextContains("Nada a revisar")
        onNodeWithText("Parou antes do fim", substring = true).assertIsDisplayed()
    }

    @Test
    fun noGenerationsSaysWhereTheyComeFrom() = runTallUiTest {
        open(ScriptedReview())
        onNodeWithTag("review-empty").assertIsDisplayed()
    }

    @Test
    fun openingAGenerationShowsOnlyTheDraftsWithTheCountsOfEachStatus() = runTallUiTest {
        open(review(), runId = 1)
        onNodeWithText("O que é uma célula?").assertIsDisplayed()
        onNodeWithText("Já aprovado.").assertDoesNotExist()
        onNodeWithText("Rascunhos (3)").assertIsDisplayed()
        onNodeWithText("Aprovados (1)").assertIsDisplayed()
        onNodeWithText("Descartados (1)").assertIsDisplayed()
    }

    @Test
    fun theFilterShowsTheApprovedAndTheDiscarded() = runTallUiTest {
        open(review(), runId = 1)
        onNodeWithTag("status-approved").performClick()
        waitForIdle()
        onNodeWithText("Já aprovado.").assertIsDisplayed()
        onNodeWithTag("status-all").performClick()
        waitForIdle()
        onNodeWithText("Já descartado.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun approvingAndDiscardingOneItemMovesItOutOfTheDrafts() = runTallUiTest {
        val review = review()
        open(review, runId = 1)
        onNodeWithTag("approve-1").performClick()
        waitForIdle()
        onNodeWithTag("review-notice").assertTextContains("1 aprovado.")
        onNodeWithTag("discard-2").performClick()
        onNodeWithTag("discard-confirm").performClick()
        waitForIdle()
        onNodeWithText("Rascunhos (1)").assertIsDisplayed()
        assertEquals(listOf("approved:1", "discarded:2"), review.calls)
    }

    @Test
    fun approvingAllTheDraftsAsksForTheWholeGeneration() = runTallUiTest {
        val review = review()
        open(review, runId = 1)
        onNodeWithTag("approve-all").assertTextContains("Aprovar os 3 rascunhos")
        onNodeWithTag("approve-all").performClick()
        waitForIdle()
        onNodeWithTag("no-items").assertIsDisplayed()
        assertTrue("approveAll:1" in review.calls)
    }

    @Test
    fun anApprovedItemCanBeDiscardedAndADiscardedOneRestored() = runTallUiTest {
        val review = review()
        open(review, runId = 1)
        onNodeWithTag("status-all").performClick()
        waitForIdle()
        onNodeWithTag("discard-approved-4").performScrollTo().performClick()
        onNodeWithTag("discard-confirm").performClick()
        waitForIdle()
        onNodeWithTag("restore-5").performScrollTo().performClick()
        waitForIdle()
        assertEquals(listOf("discardApproved:4", "restore:5"), review.calls)
    }

    @Test
    fun theSelectionRunsABulkActionOnTheChosenItems() = runTallUiTest {
        val review = review()
        open(review, runId = 1)
        onNodeWithTag("select-1").performClick()
        onNodeWithTag("select-2").performClick()
        onNodeWithTag("selected-count").assertTextContains("2 selecionados")
        onNodeWithTag("bulk-approve").performClick()
        waitForIdle()
        onNodeWithTag("review-notice").assertTextContains("2 itens mudaram.")
        assertEquals(listOf("bulk:approve:1,2:null"), review.calls)
    }

    @Test
    fun discardingTheSelectionAsksFirst() = runTallUiTest {
        val review = review()
        open(review, runId = 1)
        onNodeWithTag("select-1").performClick()
        onNodeWithTag("bulk-discard").performClick()
        onNodeWithText("Descartar 1 item?").assertIsDisplayed()
        onNodeWithTag("discard-cancel").performClick()
        waitForIdle()
        assertTrue(review.calls.isEmpty())
        onNodeWithTag("bulk-discard").performClick()
        onNodeWithTag("discard-confirm").performClick()
        waitForIdle()
        assertEquals(listOf("bulk:discard:1:null"), review.calls)
    }

    @Test
    fun theBulkTopicTakesTheNameTheTextHolds() = runTallUiTest {
        val review = review()
        open(review, runId = 1)
        onNodeWithTag("select-all").performClick()
        onNodeWithTag("bulk-topic").performClick()
        onNodeWithTag("bulk-topic-text").performTextReplacement("Mitocôndria")
        onNodeWithTag("bulk-topic-confirm").performClick()
        waitForIdle()
        assertEquals(listOf("bulk:topic:1,2,3:Mitocôndria"), review.calls)
    }

    @Test
    fun editingSavesTheTextAndTheTopicAndARefusalStaysInTheDialog() = runTallUiTest {
        val review = review()
        open(review, runId = 1)
        onNodeWithTag("edit-1").performClick()
        onNodeWithTag("edit-front").performTextReplacement("   ")
        onNodeWithTag("edit-save").performClick()
        waitForIdle()
        onNodeWithTag("edit-error").assertTextContains("A frente do card não pode ficar vazia.")
        onNodeWithTag("edit-front").performTextReplacement("O que é uma célula viva?")
        onNodeWithTag("edit-topic").performTextReplacement("Biologia")
        onNodeWithTag("edit-save").performClick()
        waitForIdle()
        onNodeWithText("O que é uma célula viva?").assertIsDisplayed()
        onNodeWithText("editado", substring = true).assertIsDisplayed()
        assertTrue(review.calls.last().startsWith("edit:1:O que é uma célula viva?:A unidade básica da vida.:Biologia"))
    }

    @Test
    fun aQuestionShowsItsOptionsAndTheRightOneAndEditsTheAnswer() = runTallUiTest {
        val review = review()
        open(review, runId = 2)
        onNodeWithText("A) Mitocôndria  ✓ correta").assertIsDisplayed()
        onNodeWithTag("edit-6").performScrollTo().performClick()
        onNodeWithTag("edit-answer-B").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("edit-save").performClick()
        waitForIdle()
        assertTrue(review.calls.last().endsWith(":B"))
    }

    @Test
    fun theSourceOfAnItemOpensWithItsText() = runTallUiTest {
        open(review(), runId = 1)
        onNodeWithTag("source-1").performClick()
        waitForIdle()
        onNodeWithTag("source-text").assertTextContains("A mitocôndria produz energia.", substring = true)
        onNodeWithTag("source-quote").assertIsDisplayed()
        onNodeWithTag("source-close").performClick()
        waitForIdle()
        onNodeWithTag("source-text").assertDoesNotExist()
    }

    @Test
    fun escClosesTheSourceOfAnItem() = runTallUiTest {
        open(review(), runId = 1)
        onNodeWithTag("source-1").performClick()
        waitForIdle()
        escCloses("source-close")
    }

    @Test
    fun readOnlyShowsTheItemsWithoutTheWaysToChangeThem() = runTallUiTest {
        open(review(), readOnly = true, runId = 1)
        onNodeWithText("O que é uma célula?").assertIsDisplayed()
        onNodeWithTag("approve-1").assertDoesNotExist()
        onNodeWithTag("select-1").assertDoesNotExist()
        onNodeWithTag("approve-all").assertDoesNotExist()
    }

    @Test
    fun theWayBackLeavesTheGenerationAndTheMenuLeavesItToo() = runTallUiTest {
        open(review(), runId = 1)
        onNodeWithTag("review-back").performClick()
        waitForIdle()
        onNodeWithTag("open-run-1").assertIsDisplayed()
    }

    @Test
    fun theSelectionLosesItsTopicAndIsGivenUp() = runTallUiTest {
        val review = review()
        open(review, runId = 1)

        onNodeWithTag("select-all").performClick()
        onNodeWithTag("selected-count").assertTextContains("3 selecionados")
        onNodeWithTag("bulk-no-topic").performClick()
        waitForIdle()

        onNodeWithTag("review-notice").assertTextContains("3 itens mudaram.")
        assertTrue(review.calls.single().startsWith("bulk:topic:"))
        onNodeWithTag("select-1").performClick()
        onNodeWithTag("bulk-clear").performClick()
        onNodeWithTag("selected-count").assertDoesNotExist()
    }
}
