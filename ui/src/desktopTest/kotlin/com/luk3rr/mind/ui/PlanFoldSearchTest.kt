/*
 * Filename: PlanFoldSearchTest.kt
 * Created on: December 27, 2026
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.SessionMemory
import kotlin.test.Test
import kotlin.test.assertEquals

private class Kept : SessionMemory {
    val preferences = mutableMapOf<String, String>()

    override fun load(): LastPlace? = null

    override fun save(place: LastPlace) = Unit

    override fun preference(key: String): String? = preferences[key]

    override fun savePreference(key: String, value: String?) {
        if (value == null) preferences.remove(key) else preferences[key] = value
    }
}

@OptIn(ExperimentalTestApi::class)
class PlanFoldSearchTest {
    private val memory = Kept()

    private fun ComposeUiTest.openPlan(width: Int = 1000, vararg titles: String = arrayOf("Álgebra", "Biologia")) {
        val planning = ScriptedPlanning(*titles.map { it to null }.toTypedArray())
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), width = width, memory = memory)
        goTo(Section.PLANO)
        waitForIdle()
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.addTask(lane: String, title: String) {
        press("lane-add-$lane")
        onNodeWithTag("task-title").performTextInput(title)
        press("task-save")
    }

    @Test
    fun aFoldedSubjectHidesItsTasksAndTheDeviceRemembersIt() = runComposeUiTest {
        openPlan()
        press("fold-s0")
        press("fold-s1")
        press("fold-s1")

        assertEquals("subject:s0", memory.preferences["plan-folded"])
        press("plan-fold-all")
        assertEquals("subject:s0,subject:s1", memory.preferences["plan-folded"])
        press("plan-open-all")
        assertEquals(null, memory.preferences["plan-folded"])
    }

    @Test
    fun whatWasFoldedOpensFoldedAndASearchStillShowsIt() = runComposeUiTest {
        memory.preferences["plan-folded"] = "subject:s0"
        openPlan()
        press("open-board-s0")
        val lane = "s0-l0"
        addTask(lane, "Matrizes")
        press("board-back")
        onNodeWithText("Matrizes").assertDoesNotExist()

        onNodeWithTag("plan-search").performTextInput("matriz")
        waitForIdle()

        onNodeWithText("Matrizes").assertIsDisplayed()
        onNodeWithTag("subject-s1").assertDoesNotExist()
        onNodeWithTag("plan-search").performTextReplacement("biolo")
        waitForIdle()
        onNodeWithTag("subject-s0").assertDoesNotExist()
        onNodeWithTag("subject-s1").assertIsDisplayed()
        onNodeWithTag("plan-search").performTextReplacement("química")
        waitForIdle()
        onNodeWithText("Nada encontrado.").assertIsDisplayed()

        press("filter-clear")
        onNodeWithText("Matrizes").assertDoesNotExist()
    }

    @Test
    fun aFoldedLaneShowsOnlyItsHead() = runComposeUiTest {
        openPlan()
        press("band-s0")
        addTask("s0-l0", "Matrizes")

        press("fold-s0-l0")

        onNodeWithText("Matrizes").assertDoesNotExist()
        onNodeWithTag("lane-add-s0-l0").assertDoesNotExist()
        onNodeWithTag("lane-count-s0-l0").assertTextContains("1")
    }

    @Test
    fun aFoldedStateKeepsItsHeadInTheListOfTasks() = runComposeUiTest {
        openPlan()
        press("band-s0")
        addTask("s0-l0", "Matrizes")
        goTo(Section.TAREFAS)
        waitForIdle()

        press("fold-state-TODO")

        onNodeWithText("Matrizes").assertDoesNotExist()
        onNodeWithTag("state-TODO").assertExists()
        press("plan-open-all")
        onNodeWithText("Matrizes").assertIsDisplayed()
    }

    @Test
    fun aNarrowScreenKeepsTheFiltersBehindAButton() = runComposeUiTest {
        openPlan(width = 400)
        onNodeWithTag("plan-filters").assertDoesNotExist()
        press("filters-toggle")
        onNodeWithTag("plan-filters").assertExists()
    }

    @Test
    fun aLongQueueOpensWithTheCurrentSubjectInSight() = runComposeUiTest {
        openPlan(width = 400, titles = Array(12) { "Assunto número ${it + 1}" })
        onNodeWithTag("band-s0").assertIsDisplayed()
        press("band-s0")
        press("board-back")
        repeat(7) { press("plan-advance") }
        onNodeWithTag("band-s7").assertIsDisplayed()
    }
}
