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
        type("task-stopped", "Parei na composição")
        // Enter breaks the line and saves nothing.
        onNodeWithTag("task-stopped").performKeyInput { pressKey(Key.Enter) }
        type("task-stopped", "no exemplo 3")
        type("task-review", "Quando existe a inversa")
        type("task-new-tag", "base")
        pressInside("task-add-tag")
        type("task-new-tag", "prova")
        type("task-due", "01/02/1999")
        press("task-save")

        assertCard("t0", "✓ Teoria")
        assertCard("t0", "Questões: falta")
        assertCard("t0", "Onde parei: Parei na composição")
        assertCard("t0", "Revisar: Quando existe a inversa")
        assertCard("t0", "#base")
        assertCard("t0", "#prova")
        assertCard("t0", "venceu em 01/02/1999")
        assertEquals("Parei na composição\nno exemplo 3", planning.saved?.stoppedAt)

        press("task-t0")
        pressInside("task-tag-0")
        onNodeWithTag("task-due").performScrollTo().performTextReplacement("05/12/2030")
        press("task-save")
        assertCard("t0", "prazo 05/12/2030")
        assertEquals(listOf("prova"), planning.saved?.tags)
    }

    @Test
    fun aRefusedDueDateKeepsTheDialogOpen() = runComposeUiTest {
        openBoard()
        addTask("um")
        press("task-t0")
        type("task-due", "amanhã")
        press("task-save")

        onNodeWithTag("task-problem").assertTextContains("Escreva o prazo como dd/mm/aaaa.")
    }

    @Test
    fun aReviewIsMarkedAsDoneAndTakenBack() = runComposeUiTest {
        openBoard()
        addTask("um")
        press("task-t0")
        onNodeWithTag("task-reviewed").assertDoesNotExist()
        type("task-review", "a condição")
        press("task-reviewed")

        onNodeWithTag("task-dialog").assertDoesNotExist()
        onNode(hasText("Revisar:", substring = true), useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("review-undo").assertTextContains("Desfazer revisão (um)")
        press("review-undo")

        assertCard("t0", "Revisar: a condição")
        onNodeWithTag("review-undo").assertDoesNotExist()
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
        press("task-save")
        assertCard("t0", "Aula: falta")
        assertCard("t0", "Resumo: falta")
    }
}
