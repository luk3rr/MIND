/*
 * Filename: TaskDetailsScreensTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class TaskDetailsScreensTest {
    private fun ComposeUiTest.openBoard(): ScriptedPlanning {
        val planning = ScriptedPlanning("Álgebra" to null)
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), width = 1100)
        goTo(Section.PLANO)
        waitForIdle()
        press("band-s0")
        return planning
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    /** Presses something of the dialog of a task, which scrolls. */
    private fun ComposeUiTest.pressInside(tag: String) {
        onNodeWithTag(tag).performScrollTo()
        press(tag)
    }

    private fun ComposeUiTest.type(tag: String, text: String) {
        onNodeWithTag(tag).performScrollTo().performTextInput(text)
        waitForIdle()
    }

    /** Chooses a day of the month the calendar of the due date opens on. */
    private fun ComposeUiTest.pickDay(day: Int) {
        pressInside("task-due")
        pressInside("task-due-day-$day")
    }

    private fun ComposeUiTest.addTask(title: String) {
        press("board-new-task")
        type("task-title", title)
        press("task-save")
    }

    private fun ComposeUiTest.assertCard(task: String, text: String) {
        onNode(hasText(text, substring = true) and hasAnyAncestor(hasTestTag("task-$task")), useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun whatIsWrittenOnATaskShowsOnItsCard() = runComposeUiTest {
        val planning = openBoard()
        press("board-new-task")
        type("task-title", "Função inversa")
        pressInside("task-marker-m0")
        type("task-description", "Parei na composição")
        // Enter breaks the line and saves nothing.
        onNodeWithTag("task-description").performKeyInput { pressKey(Key.Enter) }
        type("task-description", "no exemplo 3")
        type("task-new-tag", "base")
        pressInside("task-add-tag")
        type("task-new-tag", "prova")
        pickDay(8)
        press("task-save")

        assertCard("t0", "Teoria")
        onNode(
            hasText("Questões") and hasAnyAncestor(hasTestTag("task-t0")),
            useUnmergedTree = true,
        ).assertDoesNotExist()
        // The description, which may be long, is read by opening the task.
        onNode(hasText("Parei na composição", substring = true), useUnmergedTree = true).assertDoesNotExist()
        assertCard("t0", "#base")
        assertCard("t0", "#prova")
        assertCard("t0", "venceu em 08/01/1999")
        assertEquals("Parei na composição\nno exemplo 3", planning.saved?.description)

        press("task-t0")
        pressInside("task-description-mode-raw")
        onNodeWithTag("task-description").performScrollTo().assertTextContains("Parei na composição", substring = true)
        pressInside("task-tag-0")
        // The calendar opens on the month of the date there is.
        pressInside("task-due")
        onNodeWithTag("task-due-month").assertTextContains("janeiro de 1999")
        pressInside("task-due-next")
        pressInside("task-due-day-5")
        onNodeWithTag("task-due-calendar").assertDoesNotExist()
        press("task-save")
        assertCard("t0", "venceu em 05/02/1999")
        assertEquals(listOf("prova"), planning.saved?.tags)
    }

    @Test
    fun aDueDateIsChosenInTheCalendarAndTakenAway() = runComposeUiTest {
        val planning = openBoard()
        addTask("um")
        press("task-t0")
        onNodeWithTag("task-due").assertTextContains("Escolher data ▾")
        pickDay(20)
        onNodeWithTag("task-due").assertTextContains("20/01/1999 ▾")
        press("task-save")
        assertEquals("1999-01-20", planning.saved?.due)

        press("task-t0")
        pressInside("task-due-clear")
        onNodeWithTag("task-due").assertTextContains("Escolher data ▾")
        press("task-save")
        assertEquals("", planning.saved?.due)
    }

    @Test
    fun aRefusedTaskKeepsTheDialogOpen() = runComposeUiTest {
        openBoard()
        addTask("um")
        press("task-t0")
        type("task-new-tag", "a".repeat(41))
        press("task-save")

        onNodeWithTag("task-problem").assertTextContains("Use até 40 caracteres em uma tag.")
    }

    @Test
    fun aTaskIsPutUnderAParentOfOneLevel() = runComposeUiTest {
        openBoard()
        addTask("pai")
        addTask("filha")
        press("task-t1")
        pressInside("task-parent")
        press("task-parent-1")
        press("task-save")

        assertCard("t1", "↳ em pai")
        assertCard("t0", "0 de 1 filhas feitas")
        press("task-t0")
        onNodeWithTag("task-parent").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun theMarkersAreOrganizedFromATaskWhichWaits() = runComposeUiTest {
        openBoard()
        press("board-new-task")
        type("task-title", "um")
        pressInside("task-edit-markers")
        onNodeWithTag("marker-dialog").assertIsDisplayed()
        type("marker-title", "Resumo")
        pressInside("marker-add")
        pressInside("marker-up-m2")
        onNodeWithTag("marker-name-m0").performScrollTo().performTextReplacement("Aula")
        pressInside("marker-delete-m1")
        press("marker-delete-confirm")
        press("marker-close")

        onNodeWithTag("task-title").assertTextContains("um")
        onNodeWithTag("task-marker-m1").assertDoesNotExist()
        onNodeWithTag("task-marker-m2").assertExists()
        pressInside("task-marker-m0")
        pressInside("task-marker-m2")
        press("task-save")
        assertCard("t0", "Aula")
        assertCard("t0", "Resumo")
    }

    @Test
    fun escClosesTheCalendarAndTheCategoriesBeforeTheTask() = runComposeUiTest {
        openBoard()
        press("board-new-task")
        type("task-title", "um")
        pressInside("task-due")
        escCloses("task-due-calendar")
        pressInside("task-edit-markers")
        pressInside("marker-delete-m1")
        escCloses("marker-delete-confirm")
        escCloses("marker-close")
        onNodeWithTag("task-title").assertTextContains("um")
    }
}
