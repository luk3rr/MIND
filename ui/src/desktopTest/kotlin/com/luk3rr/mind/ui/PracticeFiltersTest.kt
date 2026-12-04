/*
 * Filename: PracticeFiltersTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.MixBy
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.core.contract.StudyFilter
import com.luk3rr.mind.ui.app.Section
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val FACETS = StudyFacets(
    topics = listOf(
        Facet(JsonPrimitive(1), "Química", 12),
        Facet(JsonPrimitive(2), "Geologia", 5),
        Facet(JsonNull, "Sem tópico", 2),
    ),
    materials = listOf(Facet(JsonPrimitive(7), "Apostila", 9)),
    subtypes = listOf(Facet(JsonPrimitive("multipla_escolha"), "Múltipla escolha", 15)),
    cards = 0,
    questions = 19,
)

@OptIn(ExperimentalTestApi::class)
class PracticeFiltersTest {
    private fun androidx.compose.ui.test.ComposeUiTest.open(practice: ScriptedPractice) {
        show(ScriptedCore(ScriptedStudy(cards(1)), practice = practice))
        goTo(Section.PRATICAR)
        waitForIdle()
    }

    private fun practice() = ScriptedPractice(listOf(1, 2, 3)).also { it.facetsOf = FACETS }

    @Test
    fun theChoicesShowHowManyQuestionsEachHolds() = runComposeUiTest {
        open(practice())
        onNodeWithTag("filter-topic").performClick()
        onNodeWithText("Química (12)").assertIsDisplayed()
        onNodeWithText("Geologia (5)").assertIsDisplayed()
    }

    @Test
    fun choosingATopicRestartsTheQueueWithThatFilter() = runComposeUiTest {
        val practice = practice()
        open(practice)
        assertNull(practice.requests.last().filter)
        onNodeWithTag("filter-topic").performClick()
        onNodeWithTag("filter-topic-1").performClick()
        waitForIdle()
        assertEquals(StudyFilter(topicId = 1), practice.requests.last().filter)
        onNodeWithText("Tópico: Química (12)").assertIsDisplayed()
    }

    @Test
    fun theFiltersAddUpAndCanBeClearedOneByOne() = runComposeUiTest {
        val practice = practice()
        open(practice)
        onNodeWithTag("filter-topic").performClick()
        onNodeWithTag("filter-topic-2").performClick()
        onNodeWithTag("filter-material").performClick()
        onNodeWithTag("filter-material-1").performClick()
        onNodeWithTag("filter-type").performClick()
        onNodeWithTag("filter-type-1").performClick()
        waitForIdle()
        assertEquals(
            StudyFilter(topicId = 2, materialId = 7, subtype = "multipla_escolha"),
            practice.requests.last().filter,
        )
        onNodeWithTag("filter-material").performClick()
        onNodeWithTag("filter-material-0").performClick()
        waitForIdle()
        assertEquals(StudyFilter(topicId = 2, subtype = "multipla_escolha"), practice.requests.last().filter)
    }

    @Test
    fun theMixIsChosenForTheSession() = runComposeUiTest {
        val practice = practice()
        open(practice)
        assertNull(practice.requests.last().mix)
        onNodeWithTag("mix").performClick()
        onNodeWithTag("mix-3").performClick()
        waitForIdle()
        assertEquals(MixBy.MATERIAL, practice.requests.last().mix?.by)
        onNodeWithTag("mix").performClick()
        onNodeWithTag("mix-1").performClick()
        waitForIdle()
        assertNull(practice.requests.last().mix)
    }

    @Test
    fun withoutAnExplicitChoiceTheAlternateTopicsSettingStillApplies() = runComposeUiTest {
        val practice = ScriptedPractice(
            listOf(1, 2),
            com.luk3rr.mind.core.contract.PracticeSettingsInfo(
                com.luk3rr.mind.core.contract.FeedbackMode.IMMEDIATE,
                false,
                true,
            ),
        )
        open(practice)
        assertEquals(MixBy.TOPIC, practice.requests.last().mix?.by)
    }
}
