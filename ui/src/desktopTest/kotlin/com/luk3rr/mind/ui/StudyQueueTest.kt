/*
 * Filename: StudyQueueTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.FeedbackMode
import com.luk3rr.mind.core.contract.MixBy
import com.luk3rr.mind.core.contract.PracticeSettingsInfo
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.core.contract.StudyFilter
import com.luk3rr.mind.ui.app.FilterStore
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.STUDY_SCREEN_TAG
import com.luk3rr.mind.ui.app.SessionMemory
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val CARD_FACETS = StudyFacets(
    topics = listOf(Facet(JsonPrimitive(1), "Química", 3)),
    materials = listOf(Facet(JsonPrimitive(7), "Apostila", 2)),
    subtypes = listOf(Facet(JsonPrimitive("qa"), "qa", 3)),
    cards = 3,
    questions = 0,
)

private class Filters : SessionMemory {
    val saved = mutableMapOf<String, String>()

    override fun load(): LastPlace? = null

    override fun save(place: LastPlace) = Unit

    override fun preference(key: String): String? = saved[key]

    override fun savePreference(key: String, value: String?) {
        if (value == null) saved.remove(key) else saved[key] = value
    }
}

@OptIn(ExperimentalTestApi::class)
class StudyQueueTest {
    private fun study(ids: IntArray = intArrayOf(7, 8)) = ScriptedStudy(cards(*ids)).also { it.facets = CARD_FACETS }

    private fun androidx.compose.ui.test.ComposeUiTest.open(core: ScriptedCore) {
        show(core)
        onNodeWithTag("study-now").performClick()
        waitForIdle()
    }

    @Test
    fun choosingATopicAsksTheQueueForItAndTurnsTheMixOff() = runComposeUiTest {
        val study = study()
        val practice = ScriptedPractice(listOf(1), PracticeSettingsInfo(FeedbackMode.IMMEDIATE, false, true))
        open(ScriptedCore(study, practice = practice))
        assertEquals(MixBy.TOPIC, study.asked.last().mix?.by, "the practice of the workspace mixes")
        onNodeWithTag("filter-topic").performClick()
        onNodeWithTag("filter-topic-1").performClick()
        waitForIdle()
        assertEquals(StudyFilter(topicId = 1), study.asked.last().filter)
        assertNull(study.asked.last().mix)
        onNodeWithText("Misturar: desligado com filtro").assertIsDisplayed()
        onNodeWithTag("filter-clear").performClick()
        waitForIdle()
        assertNull(study.asked.last().filter)
    }

    @Test
    fun theTypesAreNamedAndTheMixCanBeChosen() = runComposeUiTest {
        val study = study()
        open(ScriptedCore(study))
        onNodeWithTag("filter-type").performClick()
        onNodeWithText("Pergunta e resposta (3)").assertIsDisplayed()
        onNodeWithTag("filter-type-0").performClick()
        onNodeWithTag("mix").performClick()
        onNodeWithTag("mix-3").performClick()
        waitForIdle()
        assertEquals(MixBy.MATERIAL, study.asked.last().mix?.by)
    }

    @Test
    fun theFilterIsRememberedAndWhatNoLongerExistsIsDropped() {
        val memory = Filters()
        val store = FilterStore(memory, "k")
        store.save(StudyFilter(topicId = 1, subtype = "qa"))
        assertEquals("topic:1|subtype:qa", memory.saved["filter.k"])
        assertEquals(StudyFilter(topicId = 1, subtype = "qa"), store.load())
        store.save(StudyFilter())
        assertTrue(memory.saved.isEmpty())
        memory.saved["filter.k"] = "topic:99|material:7"
        runComposeUiTest {
            val study = study()
            val model = com.luk3rr.mind.ui.app.StudyRunModel(ScriptedCore(study), 1, { NOW }, store)
            kotlinx.coroutines.runBlocking { model.open() }
            assertEquals(StudyFilter(materialId = 7), study.asked.last().filter)
            assertEquals("material:7", memory.saved["filter.k"])
        }
    }

    @Test
    fun cardsThatWaitCanBeStudiedBeforeTheirTime() = runComposeUiTest {
        val study = ScriptedStudy(emptyList()).also { it.waitingDue = "2099-01-01T16:00:00.000Z" }
        open(ScriptedCore(study))
        onNodeWithTag("study-early").performClick()
        waitForIdle()
        assertEquals(true, study.asked.last().early)
    }

    @Test
    fun theDailyLimitOffersMoreNewCardsAndTheSettings() = runComposeUiTest {
        val study = ScriptedStudy(emptyList()).also { it.newWaiting = 4 }
        open(ScriptedCore(study))
        onNodeWithText("Estudar mais 4 novos").performClick()
        waitForIdle()
        assertEquals(10, study.extraNewAsked)
        onNodeWithTag("change-limit").performClick()
        waitForIdle()
        onNodeWithTag("settings-new").assertIsDisplayed()
    }

    @Test
    fun controlZUndoesTheLastRating() = runComposeUiTest {
        val study = study()
        open(ScriptedCore(study))
        onNodeWithTag("reveal").performClick()
        onNodeWithTag("rate-3").performClick()
        waitForIdle()
        onNodeWithTag(STUDY_SCREEN_TAG).requestFocus()
        onNodeWithTag(STUDY_SCREEN_TAG).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) } }
        waitForIdle()
        assertEquals(1, study.undone)
    }

    @Test
    fun theWholeAlgorithmCanBeSetAndPutBackToItsDefaults() = runComposeUiTest {
        val study = study()
        open(ScriptedCore(study))
        onNodeWithText("Ajustes").performClick()
        waitForIdle()
        onNodeWithTag("settings-max").performScrollTo().performTextClearance()
        onNodeWithTag("settings-max").performTextInput("100")
        onNodeWithTag("settings-fuzz").performScrollTo().performClick()
        onNodeWithTag("settings-restore").performScrollTo().performClick()
        onNodeWithTag("settings-relearning").performScrollTo().performTextClearance()
        onNodeWithTag("settings-relearning").performTextInput("5m")
        onNodeWithTag("settings-save").performClick()
        waitForIdle()
        val saved = study.savedSettings.single()
        assertEquals(36_500, saved.maximumInterval)
        assertEquals(true, saved.enableFuzz)
        assertEquals("5m", saved.relearningSteps)
    }

    @Test
    fun escClosesTheSettingsOfTheStudy() = runComposeUiTest {
        open(ScriptedCore(study()))
        onNodeWithText("Ajustes").performClick()
        waitForIdle()
        escCloses("settings-save")
    }
}
