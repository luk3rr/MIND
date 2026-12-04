/*
 * Filename: ListsPagingTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

/** The search and the pages of the long lists, and the way from a topic to its items. */
@OptIn(ExperimentalTestApi::class)
class ListsPagingTest {
    private val review = ScriptedReview(
        runs = mutableListOf(run(1)),
        items = (1..12).map { reviewItem(it, "Pergunta $it", "Resposta $it") }.toMutableList(),
    )
    private val library = ScriptedLibrary((1..11).map { material(it, "Apostila $it") }.toMutableList())

    private fun core() = ScriptedCore(
        ScriptedStudy(cards(7)),
        review = review,
        library = library,
        topics = ScriptedTopics("Biologia"),
    )

    private fun ComposeUiTest.tap(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.type(tag: String, words: String) {
        onNodeWithTag(tag).performScrollTo().performTextReplacement(words)
        waitForIdle()
    }

    private fun ComposeUiTest.open(section: Section) {
        show(core())
        goTo(section)
        waitForIdle()
    }

    @Test
    fun theItemsOfAGenerationComeInPagesAndSelectAllTakesOnlyWhatTheSearchFound() = runComposeUiTest {
        open(Section.REVISAO)
        tap("open-run-1")
        onNodeWithTag("item-11").assertDoesNotExist()
        tap("list-next")
        onNodeWithTag("item-11").assertExists()

        type("review-search", "pergunta 12")
        tap("select-all")

        onNodeWithTag("selected-count").assertTextContains("1 selecionado")
        tap("bulk-approve")
        assertEquals(listOf("bulk:approve:12:null"), review.calls)
    }

    @Test
    fun theMaterialsAreFilteredByTitle() = runComposeUiTest {
        open(Section.BIBLIOTECA)
        onNodeWithTag("list-range").assertTextContains("1–10 de 11")

        type("materials-search", "apostila 11")

        onNodeWithText("Apostila 11").assertExists()
        onNodeWithText("Apostila 2").assertDoesNotExist()
    }

    @Test
    fun aTopicShowsHowItsAnswersWentAndLeadsToItsItems() = runComposeUiTest {
        open(Section.ESTATISTICAS)
        onCell("topic-1", "90%").assertExists()
        onCell("topic-1", "20").assertExists()

        tap("items-of-1")

        onNodeWithTag("items-topic-filter").assertTextContains("Tópico: Biologia")
    }

    @Test
    fun aTopicIsFoundByTypingInTheFilterAndInTheFieldOfAnItem() = runComposeUiTest {
        val names = (1..12).map { "Tema $it" } + "Citologia"
        show(ScriptedCore(ScriptedStudy(cards(7)), topics = ScriptedTopics(*names.toTypedArray())))
        goTo(Section.ITENS)
        waitForIdle()

        tap("items-topic-filter")
        onNodeWithTag("items-topic-filter-search").performTextReplacement("cito")
        waitForIdle()
        onNodeWithTag("items-topic-filter-1").assertDoesNotExist()
        onNodeWithTag("items-topic-filter-14").performClick()
        waitForIdle()
        onNodeWithTag("items-topic-filter").assertTextContains("Tópico: Citologia")

        tap("novo-open")
        type("novo-topic", "cito")
        tap("novo-topic-13")
        onNodeWithTag("novo-topic").assertTextContains("Citologia")
    }
}
