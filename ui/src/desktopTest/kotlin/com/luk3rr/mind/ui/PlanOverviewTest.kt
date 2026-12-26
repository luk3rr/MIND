/*
 * Filename: PlanOverviewTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

private const val MANY_SUBJECTS = 30
private const val MANY_TASKS = 500

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class PlanOverviewTest {
    /** Two subjects: three tasks in the first, one overdue in the second. */
    private fun planning() = ScriptedPlanning("Álgebra" to null, "Biologia" to 5).also { planning ->
        runBlocking {
            planning.createTask(TaskDraft("s0", "s0-l0", "Funções", tags = listOf("base")))
            planning.createTask(TaskDraft("s0", "s0-l1", "Limites"))
            planning.createTask(TaskDraft("s0", "s0-l2", "Domínio"))
            planning.createTask(TaskDraft("s1", "s1-l0", "Citologia", description = "organelas", due = "1999-02-01"))
        }
    }

    private fun ComposeUiTest.open(planning: ScriptedPlanning, section: Section, width: Int = 1100) {
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), width = width)
        goTo(section)
        waitForIdle()
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.pick(filter: String, index: Int) {
        press("filter-$filter")
        press("filter-$filter-$index")
    }

    private fun ComposeUiTest.assertIn(container: String, text: String) {
        onNode(hasText(text, substring = true) and hasAnyAncestor(hasTestTag(container)), useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun theCycleShowsHowFarEachSubjectIsAndItsTasks() = runComposeUiTest {
        open(planning(), Section.PLANO)

        assertIn("progress-s0", "1 de 3 feitas · 1 em andamento")
        assertIn("progress-s1", "0 de 1 feitas · 0 em andamento")
        assertIn("subject-s0", "Funções")
        assertIn("subject-s1", "Citologia")
        press("task-t3")
        onNodeWithTag("task-title").assertTextContains("Citologia")
    }

    @Test
    fun aSubjectWithoutTasksSaysSo() = runComposeUiTest {
        open(ScriptedPlanning("Álgebra" to null), Section.PLANO)

        assertIn("progress-s0", "sem tarefas")
    }

    @Test
    fun allTasksStandByStateWithTheirSubjectAndLane() = runComposeUiTest {
        open(planning(), Section.TAREFAS)

        onNodeWithTag(SCREEN_TITLE_TAG).assertTextContains("Tarefas")
        onNodeWithTag("tasks-count").assertTextContains("4 de 4")
        assertIn("task-t1", "Álgebra · Fazendo")
        assertIn("task-t3", "Biologia · A fazer")
        assertIn("state-${LaneState.TODO}", "2")
        onAllNodesWithTag("task-t0").assertCountEquals(1)
        onNodeWithTag("filter-clear").assertIsNotEnabled()
    }

    @Test
    fun filtersCombineAndAreClearedAtOnce() = runComposeUiTest {
        open(planning(), Section.TAREFAS)

        pick("due", 1)
        onNodeWithTag("tasks-count").assertTextContains("1 de 4")
        onNodeWithTag("task-t0").assertDoesNotExist()
        pick("subject", 1)
        onNodeWithTag("tasks-count").assertTextContains("0 de 4")
        press("filter-clear")
        pick("lane", 2)
        onNodeWithTag("task-t1").assertIsDisplayed()
        onNodeWithTag("tasks-count").assertTextContains("1 de 4")
        press("filter-clear")
        pick("tag", 1)
        onNodeWithTag("task-t0").assertIsDisplayed()
        onNodeWithTag("tasks-count").assertTextContains("1 de 4")
        press("filter-clear")
        pick("due", 1)
        onNodeWithTag("task-t3").assertIsDisplayed()
        onNodeWithTag("tasks-count").assertTextContains("1 de 4")
    }

    @Test
    fun theFiltersHoldInTheCycleToo() = runComposeUiTest {
        open(planning(), Section.TAREFAS)
        pick("due", 1)

        press("tab-PLANO")

        onNodeWithTag("task-t0").assertDoesNotExist()
        onNodeWithTag("task-t3").assertIsDisplayed()
        assertIn("subject-s0", "Nenhuma tarefa neste filtro.")
        pick("subject", 2)
        onNodeWithTag("subject-s0").assertDoesNotExist()
        press("filter-clear")
        onNodeWithTag("task-t0").assertIsDisplayed()
    }

    @Test
    fun onANarrowScreenTheStatesAreOneList() = runComposeUiTest {
        open(planning(), Section.TAREFAS, width = 480)

        val todo = onNodeWithTag("state-${LaneState.TODO}").fetchSemanticsNode().boundsInRoot
        val card = onNodeWithTag("task-t0").fetchSemanticsNode().boundsInRoot
        assertTrue(card.top >= todo.bottom && card.width > todo.width * 0.9f)
    }

    @Test
    fun aLargePlanningOpensAndFiltersInUnderASecond() = runComposeUiTest {
        val planning = ScriptedPlanning(*Array(MANY_SUBJECTS) { "Assunto $it" to null })
        runBlocking {
            repeat(MANY_TASKS) {
                val subject = "s${it % MANY_SUBJECTS}"
                val tags = if (it % 5 == 0) listOf("rever") else emptyList()
                planning.createTask(TaskDraft(subject, "$subject-l${it % 3}", "Tarefa $it", tags = tags))
            }
        }
        open(planning, Section.PLANO)
        // Once first, so that what is measured is the screen and not the first run of its code.
        press("tab-TAREFAS")
        press("tab-PLANO")

        val opening = measureTime { press("tab-TAREFAS") }
        val filtering = measureTime { pick("tag", 1) }
        val cycle = measureTime { press("tab-PLANO") }

        onNodeWithTag(SCREEN_TITLE_TAG).assertTextContains("Ciclo")
        listOf(opening, filtering, cycle).forEach { assertTrue(it < 1.seconds, "took $it") }
    }

    private fun ComposeUiTest.bounds(tag: String) = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun ComposeUiTest.drag(card: String, column: LaneState) {
        val start = bounds(card).topLeft + Offset(10f, 10f)
        val target = bounds("state-$column").bottomCenter + Offset(0f, 200f)
        onRoot().performMouseInput {
            moveTo(start)
            press()
            moveTo((start + target) / 2f)
            moveTo(target)
            release()
        }
        waitForIdle()
    }

    @Test
    fun aTaskIsCreatedInTheListOfAllTasks() = runComposeUiTest {
        open(planning(), Section.TAREFAS)

        press("tasks-new")
        onNodeWithTag("task-title").performTextInput("Integrais")
        press("task-save")

        onNodeWithTag("tasks-count").assertTextContains("5 de 5")
        assertIn("task-t4", "Álgebra · A fazer")
    }

    @Test
    fun aTaskOfTheListMovesWithItsButton() = runComposeUiTest {
        open(planning(), Section.TAREFAS)

        press("move-t3")
        press("move-t3-s1-l2")

        assertIn("task-t3", "Biologia · Feito")
    }

    @Test
    fun aTaskDraggedToAnotherStateGoesToTheLaneOfItsSubject() = runComposeUiTest {
        open(planning(), Section.TAREFAS)

        drag("task-t3", LaneState.DOING)

        assertIn("task-t3", "Biologia · Fazendo")
        assertIn("state-${LaneState.DOING}", "2")
        onNodeWithTag("carried-card").assertDoesNotExist()
        onNodeWithTag("task-dialog").assertDoesNotExist()
    }

    @Test
    fun aCarriedTaskOpensASpaceInTheColumnUnderIt() = runComposeUiTest {
        open(planning(), Section.TAREFAS)
        val start = bounds("task-t0").topLeft + Offset(10f, 10f)
        val target = bounds("state-${LaneState.DONE}").bottomCenter + Offset(0f, 200f)

        onRoot().performMouseInput {
            moveTo(start)
            press()
            moveTo(target)
        }
        waitForIdle()

        check(bounds("drag-gap").left >= bounds("state-${LaneState.DONE}").left) { "no space in the column" }
        onRoot().performMouseInput { release() }
        waitForIdle()
        onNodeWithTag("drag-gap").assertDoesNotExist()
        assertIn("task-t0", "Álgebra · Feito")
    }

    @Test
    fun aFingerDragsATaskOfTheListAfterHoldingIt() = runComposeUiTest {
        open(planning(), Section.TAREFAS)
        val start = bounds("task-t0").topLeft + Offset(10f, 10f)
        val target = bounds("state-${LaneState.DOING}").bottomCenter + Offset(0f, 200f)

        onRoot().performTouchInput { down(start) }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        onRoot().performTouchInput {
            moveTo(target)
            up()
        }
        waitForIdle()

        assertIn("task-t0", "Álgebra · Fazendo")
    }
}
