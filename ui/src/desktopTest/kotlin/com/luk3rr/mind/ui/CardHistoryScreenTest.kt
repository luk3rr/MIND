/*
 * Filename: CardHistoryScreenTest.kt
 * Created on: January 1, 2027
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
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.planning.CardHistory
import com.luk3rr.mind.core.planning.ChangeOrigin
import com.luk3rr.mind.core.planning.EditedField
import com.luk3rr.mind.core.planning.LaneSpot
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneTime
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.planning.TaskEvent
import com.luk3rr.mind.core.planning.TaskEventKind
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

private val TODO = LaneSpot("s0", "s0-l0", "A fazer", LaneState.TODO)
private val DONE = LaneSpot("s0", "s0-l2", "Feito", LaneState.DONE)

private fun history(fromStart: Boolean = true) = CardHistory(
    uid = "t0",
    id = null,
    title = "Funções",
    subjectUid = "s0",
    subject = "Álgebra",
    lane = "Feito",
    state = LaneState.DONE,
    archived = false,
    createdAt = "2027-01-01T10:00:00.000Z",
    events = listOf(
        TaskEvent("e1", "t0", "2027-01-01T10:00:00.000Z", TaskEventKind.CREATED, to = TODO),
        TaskEvent(
            "e2",
            "t0",
            "2027-01-03T14:00:00.000Z",
            TaskEventKind.MOVED,
            ChangeOrigin.MCP,
            "claude-code",
            from = TODO,
            to = DONE,
        ),
        TaskEvent(
            "e3",
            "t0",
            "2027-01-03T15:00:00.000Z",
            TaskEventKind.EDITED,
            fields = setOf(EditedField.DESCRIPTION, EditedField.TITLE),
        ),
    ),
    times = listOf(
        LaneTime("s0-l0", "A fazer", LaneState.TODO, 183_600),
        LaneTime("s0-l2", "Feito", LaneState.DONE, 3_900, current = true),
    ),
    fromStart = fromStart,
    startedAt = null,
    completedAt = "2027-01-03T14:00:00.000Z",
    superseded = false,
)

@OptIn(ExperimentalTestApi::class)
class CardHistoryScreenTest {
    private fun ComposeUiTest.open(width: Int, section: Section, shown: CardHistory = history()) {
        val planning = ScriptedPlanning("Álgebra" to null)
        runBlocking { planning.createTask(TaskDraft("s0", "s0-l0", "Funções")) }
        planning.histories = listOf(shown)
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), width = width)
        goTo(section)
        waitForIdle()
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.assertHistoryShown() {
        onNodeWithText("Movido de A fazer para Feito (concluído)").assertExists()
        onNodeWithText("03/01/2027 14:00 · pela IA (claude-code)").assertExists()
        onNodeWithText("Alterado: título, descrição").assertExists()
        onNodeWithText("Feito (atual)").assertExists()
        onNodeWithText("2 d 3 h").assertExists()
        onNodeWithTag("history-close").assertIsDisplayed()
    }

    @Test
    fun theContextMenuAndTheDialogOfACardOpenItsHistoryAtEveryWidth() {
        listOf(1000, 800, 380).forEach { width ->
            listOf(Section.PLANO, Section.TAREFAS).forEach { section ->
                runComposeUiTest {
                    open(width, section)
                    onNodeWithTag("task-t0").performScrollTo().performMouseInput { rightClick() }
                    waitForIdle()
                    press("history-t0")
                    assertHistoryShown()
                    press("history-close")
                    onNodeWithTag("history").assertDoesNotExist()

                    press("task-t0")
                    press("task-history")
                    assertHistoryShown()
                    press("history-close")
                    onNodeWithTag("task-title").assertTextContains("Funções")
                }
            }
        }
    }

    @Test
    fun aCardOfBeforeTheHistorySaysWhatIsNotKnown() = runComposeUiTest {
        open(380, Section.PLANO, history(fromStart = false))
        press("task-t0")
        press("task-history")

        onNodeWithTag("history-partial").assertExists()
    }
}
