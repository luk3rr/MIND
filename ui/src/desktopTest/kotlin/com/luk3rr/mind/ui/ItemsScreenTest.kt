/*
 * Filename: ItemsScreenTest.kt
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun catalogItem(
    id: Int,
    front: String,
    status: String = "approved",
    origin: String = "manual",
    topicId: Int? = 1,
) = ItemInfo(
    id, "card", "qa", front, "verso $id", status, topicId, topicId?.let { "Células" }, 7, "Biologia celular", false,
    "2026-03-10T15:00:00.000Z", origin, "Biologia celular", 3, false,
)

/** The section with every item of the workspace. */
@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class ItemsScreenTest {
    private val review = ScriptedReview(
        items = (1..25).map { reviewItem(it, "Pergunta $it", "verso $it", status = "approved") }.toMutableList(),
    )

    private val catalog = (1..25).map { catalogItem(it, "Pergunta $it") } +
        catalogItem(26, "A {{c1::mitocôndria}} produz energia", "draft", "generated", topicId = null) +
        catalogItem(27, "Pergunta descartada", "discarded")

    private fun core(readOnly: Boolean = false) =
        ScriptedCore(ScriptedStudy(cards(7)), review = review, topics = ScriptedTopics("Células"), readOnly = readOnly)
            .also { it.catalog = catalog }

    private fun ComposeUiTest.tap(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    /** A button of a dialog or of a menu, which is in no screen that scrolls. */
    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.open(core: ScriptedCore) {
        show(core)
        goTo(Section.ITENS)
        waitForIdle()
    }

    @Test
    fun theItemsInUseComeInPagesOfTwenty() = runComposeUiTest {
        open(core())

        onNodeWithTag("items-count").assertTextContains("26 de 27 itens · 1 sem tópico")
        onNodeWithTag("catalog-20").assertExists()
        onNodeWithTag("catalog-21").assertDoesNotExist()
        onNodeWithTag("list-range").assertTextContains("1–20 de 26")

        tap("list-next")

        onNodeWithTag("catalog-21").assertExists()
        onNodeWithTag("catalog-1").assertDoesNotExist()
        onNodeWithTag("list-range").assertTextContains("21–26 de 26")
    }

    @Test
    fun theSearchIgnoresAccentsAndSaysWhenNothingMatches() = runComposeUiTest {
        open(core())

        onNodeWithTag("items-search").performScrollTo().performTextReplacement("mitocondria energia")
        waitForIdle()
        onNodeWithTag("catalog-26").assertExists()
        onNodeWithTag("catalog-1").assertDoesNotExist()
        onNodeWithText("A [mitocôndria] produz energia").assertExists()

        onNodeWithTag("items-search").performScrollTo().performTextReplacement("lisossomo")
        waitForIdle()
        onNodeWithTag("list-no-matches").assertTextContains("Nenhum resultado para “lisossomo”.")
    }

    @Test
    fun theFiltersNarrowTheListAndAreClearedAtOnce() = runComposeUiTest {
        open(core())

        tap("items-origin")
        press("items-origin-1")
        onNodeWithTag("items-count").assertTextContains("1 de 27", substring = true)
        onCell("catalog-26", "Rascunho").assertExists()
        onCell("catalog-26", "Sem tópico").assertExists()

        tap("items-reset")
        tap("items-status")
        press("items-status-3")
        onNodeWithTag("catalog-27").assertExists()
        onNodeWithTag("catalog-edit-27").assertDoesNotExist()

        tap("items-kind")
        press("items-kind-2")
        onNodeWithTag("items-empty").assertExists()
    }

    @Test
    fun everythingTheSearchFoundIsSelectedAndDiscardedAtOnce() = runComposeUiTest {
        open(core())

        tap("items-select-matched")
        onNodeWithTag("items-selected").assertTextContains("26 selecionados")
        tap("items-select-matched")
        onNodeWithTag("items-selected").assertDoesNotExist()
        tap("catalog-select-1")
        tap("catalog-select-2")

        tap("items-discard")
        onNodeWithText("Descartar 2 itens?").assertExists()
        press("discard-cancel")
        assertTrue(review.calls.isEmpty())
        tap("items-discard")
        press("discard-confirm")

        assertEquals(listOf("bulk:discard:1,2:null"), review.calls)
        onNodeWithTag("items-notice").assertTextContains("2 itens mudaram.")
        onNodeWithTag("items-selected").assertDoesNotExist()
    }

    @Test
    fun theSelectionGetsATopicAndLosesIt() = runComposeUiTest {
        open(core())

        tap("items-select-page")
        onNodeWithTag("items-selected").assertTextContains("20 selecionados")
        tap("items-clear")
        tap("catalog-select-3")
        tap("items-topic")
        onNodeWithTag("bulk-topic-text").performTextInput("Organelas")
        press("bulk-topic-confirm")
        tap("catalog-select-3")
        tap("items-no-topic")

        assertEquals(listOf("bulk:topic:3:Organelas", "bulk:topic:3:null"), review.calls)
    }

    @Test
    fun escClosesTheDialogsOfTheSelection() = runComposeUiTest {
        open(core())
        tap("catalog-select-1")
        tap("items-topic")
        escCloses("bulk-topic-confirm")
        onNodeWithTag("items-selected").assertExists()
    }

    @Test
    fun anItemIsEditedFromTheList() = runComposeUiTest {
        open(core())

        tap("catalog-edit-4")
        onNodeWithTag("edit-front").performTextReplacement("Pergunta corrigida")
        press("edit-save")

        assertEquals("Pergunta corrigida", review.items[3].front)
        onNodeWithTag("edit-front").assertDoesNotExist()
    }

    @Test
    fun aFolderThatIsOnlyReadShowsTheItemsWithoutActions() = runComposeUiTest {
        open(core(readOnly = true))

        onNodeWithTag("catalog-1").assertIsDisplayed()
        onNodeWithTag("catalog-select-1").assertDoesNotExist()
        onNodeWithTag("catalog-edit-1").assertDoesNotExist()
        onNodeWithTag("novo-open").assertDoesNotExist()
        onNodeWithTag("items-select-page").assertDoesNotExist()
    }

    @Test
    fun aPressOnARowEditsTheItem() = runComposeUiTest {
        open(core())

        onCell("catalog-4", "Pergunta 4").performScrollTo().performClick()
        waitForIdle()

        onNodeWithTag("edit-front").assertTextContains("Pergunta 4")
    }

    @Test
    fun oneItemIsDiscardedAndRestoredFromItsRowWithoutTouchingTheSelection() = runComposeUiTest {
        open(core())
        tap("catalog-select-1")

        tap("catalog-more-2")
        press("catalog-discard-2")
        assertTrue(review.calls.isEmpty())
        press("discard-confirm")

        assertEquals(listOf("bulk:discard:2:null"), review.calls)
        onNodeWithTag("items-selected").assertTextContains("1 selecionado")

        tap("items-select-page")
        onNodeWithTag("items-selected").assertTextContains("20 selecionados")
        tap("items-clear")
        onNodeWithTag("items-selected").assertDoesNotExist()
    }

    @Test
    fun aDiscardedItemOffersToBeRestored() = runComposeUiTest {
        open(core().also { it.catalog = listOf(catalogItem(3, "Pergunta 3", "discarded")) })
        tap("items-status")
        press("items-status-3")
        tap("catalog-more-3")
        press("catalog-restore-3")

        assertEquals(listOf("bulk:restore:3:null"), review.calls)
    }
}
