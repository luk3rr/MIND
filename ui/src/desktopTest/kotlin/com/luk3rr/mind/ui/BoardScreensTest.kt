/*
 * Filename: BoardScreensTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class BoardScreensTest {
    private fun ComposeUiTest.openBoard(width: Int = 1100, writable: Boolean = true) {
        val planning = ScriptedPlanning("Álgebra" to null, "Biologia" to 5, writable = writable)
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), width = width)
        goTo(Section.PLANO)
        waitForIdle()
        press("band-s0")
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.addTask(title: String) {
        press("board-new-task")
        onNodeWithTag("task-title").performTextInput(title)
        press("task-save")
    }

    private fun ComposeUiTest.assertTaskIn(lane: String, title: String) {
        onNode(hasText(title) and hasAnyAncestor(hasTestTag("lane-$lane")), useUnmergedTree = true).assertExists()
    }

    @Test
    fun aTaskIsCreatedEditedAndDeletedWithConfirmation() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        assertTaskIn("s0-l0", "Funções")

        press("task-t0")
        onNodeWithTag("task-title").performTextReplacement("Funções inversas")
        press("task-lane")
        press("task-lane-1")
        press("task-save")
        assertTaskIn("s0-l1", "Funções inversas")

        press("task-t0")
        press("task-delete")
        press("task-delete-cancel")
        press("task-delete")
        press("task-delete-confirm")
        onNodeWithTag("task-t0").assertDoesNotExist()
    }

    @Test
    fun aTaskGoesToAnotherSubjectFromItsDialog() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        press("task-t0")
        press("task-subject")
        press("task-subject-1")
        press("task-save")

        onNodeWithTag("task-t0").assertDoesNotExist()
        press("band-s1")
        assertTaskIn("s1-l0", "Funções")
    }

    @Test
    fun aTaskMovesWithItsButton() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        press("move-t0")
        press("move-t0-s0-l2")

        assertTaskIn("s0-l2", "Funções")
    }

    @Test
    fun aTaskMovesByBeingDraggedWithTheMouse() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        val target = onNodeWithTag("lane-s0-l1").fetchSemanticsNode().boundsInRoot.center
        val card = onNodeWithTag("task-t0").fetchSemanticsNode().boundsInRoot.topLeft + Offset(10f, 10f)

        onNodeWithTag("task-t0").performMouseInput {
            moveTo(Offset(10f, 10f))
            press()
            moveBy((target - card) / 2f)
            moveBy((target - card) / 2f)
            release()
        }
        waitForIdle()

        assertTaskIn("s0-l1", "Funções")
        onNodeWithTag("task-dialog").assertDoesNotExist()
    }

    @Test
    fun aFingerDoesNotDragATask() = runComposeUiTest {
        openBoard()
        addTask("Funções")

        onNodeWithTag("task-t0").performTouchInput {
            down(Offset(10f, 10f))
            moveBy(Offset(300f, 0f))
            up()
        }
        waitForIdle()

        assertTaskIn("s0-l0", "Funções")
    }

    @Test
    fun lanesAreAddedRenamedReorderedAndDeletedWithADestination() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        press("board-lanes")
        onNodeWithTag("lane-title").performTextInput("Revisando")
        press("lane-add")
        press("lane-state-s0-l3")
        press("lane-state-s0-l3-1")
        press("lane-up-s0-l3")
        onNodeWithTag("lane-name-s0-l0").performTextReplacement("Fila")
        press("lane-destination")
        press("lane-destination-1")
        press("lane-delete-s0-l0")
        onNodeWithTag("lane-delete-text").assertTextContains("A tarefa dela vai para Fazendo.")
        press("lane-delete-confirm")
        press("lane-close")

        onNodeWithTag("lane-s0-l0").assertDoesNotExist()
        onNodeWithTag("lane-s0-l3").assertIsDisplayed()
        assertTaskIn("s0-l1", "Funções")
    }

    @Test
    fun aLaneNameThatIsRefusedKeepsTheDialogOpen() = runComposeUiTest {
        openBoard()
        press("board-lanes")
        onNodeWithTag("lane-name-s0-l0").performTextReplacement(" ")
        press("lane-close")

        onNodeWithTag("lane-problem").assertTextContains("Dê um nome à raia.")
        onNodeWithTag("lane-dialog").assertExists()
    }

    @Test
    fun onANarrowScreenTheLanesStack() = runComposeUiTest {
        openBoard(width = 480)

        val first = onNodeWithTag("lane-s0-l0").fetchSemanticsNode().boundsInRoot
        val second = onNodeWithTag("lane-s0-l1").fetchSemanticsNode().boundsInRoot
        check(second.top >= first.bottom && second.left == first.left) { "the lanes are side by side" }
    }

    @Test
    fun aReadOnlyBoardOffersNoChange() = runComposeUiTest {
        openBoard(writable = false)

        onNodeWithTag("board-new-task").assertIsNotEnabled()
        onNodeWithTag("board-lanes").assertIsNotEnabled()
        onNodeWithTag("lane-add-s0-l0").assertIsNotEnabled()
    }
}
