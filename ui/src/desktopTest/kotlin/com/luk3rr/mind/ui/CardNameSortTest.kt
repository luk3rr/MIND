/*
 * Filename: CardNameSortTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.planning.PlanSort
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.ui.app.MaterialOrder
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** The cards and the materials by name, and the order that is still there when the app is opened again. */
@OptIn(ExperimentalTestApi::class)
class CardNameSortTest {
    private val memory = Prefs()

    private fun named(): ScriptedPlanning = ScriptedPlanning("Álgebra" to null).also { planning ->
        runBlocking {
            planning.createTask(TaskDraft("s0", "s0-l0", "10. Derivadas"))
            planning.createTask(TaskDraft("s0", "s0-l0", "2. Limites"))
            planning.createTask(TaskDraft("s0", "s0-l0", "Álgebra"))
            planning.createTask(TaskDraft("s0", "s0-l1", "3. Vetores"))
        }
    }

    private fun ComposeUiTest.openPlan(width: Int) {
        show(
            ScriptedCore(ScriptedStudy(cards(1)), planning = named()),
            width = width,
            memory = memory,
        )
        goTo(Section.PLANO)
        waitForIdle()
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.sortBy(sort: PlanSort) {
        press("plan-sort")
        press("plan-sort-${sort.ordinal}")
    }

    private fun ComposeUiTest.assertOrder(vararg tags: String) {
        val tops = tags.map { onNodeWithTag(it).fetchSemanticsNode().positionInWindow.y }
        check(tops == tops.sorted()) { "out of order: ${tags.zip(tops)}" }
    }

    @Test
    fun theBoardTheCycleAndTheTasksShowTheCardsByNameAndKeepTheOrderWhenOpenedAgain() {
        listOf(1000, 800).forEach { width ->
            memory.chosen.clear()
            runComposeUiTest {
                openPlan(width)
                press("band-s0")
                sortBy(PlanSort.NAME)
                assertOrder("task-t1", "task-t0", "task-t2")
                sortBy(PlanSort.NAME_REVERSED)
                assertOrder("task-t2", "task-t0", "task-t1")
            }
            runComposeUiTest {
                openPlan(width)
                onNodeWithTag("plan-sort").assertIsDisplayed()
                assertOrder("task-t2", "task-t0", "task-t1")
                goTo(Section.TAREFAS)
                waitForIdle()
                assertOrder("task-t2", "task-t0", "task-t1")
                sortBy(PlanSort.NAME)
                assertOrder("task-t1", "task-t0", "task-t2")
            }
        }
    }

    @Test
    fun aPhoneShowsTheOrderKeptWithTheFiltersClosed() {
        runComposeUiTest {
            openPlan(380)
            press("band-s0")
            press("filters-toggle")
            sortBy(PlanSort.NAME)
        }
        runComposeUiTest {
            openPlan(380)
            press("band-s0")
            onNodeWithTag("plan-sort").performScrollTo().assertIsDisplayed()
            assertOrder("task-t1", "task-t0", "task-t2")
        }
    }

    @Test
    fun aCardDraggedToAnotherLaneLandsWhereItsNamePutsIt() = runComposeUiTest {
        openPlan(1000)
        press("band-s0")
        sortBy(PlanSort.NAME)
        val from = onNodeWithTag("task-t0").fetchSemanticsNode().boundsInWindow.center
        val to = onNodeWithTag("lane-s0-l1").fetchSemanticsNode().boundsInWindow.center

        onRoot().performMouseInput {
            moveTo(from)
            press()
            moveTo(from + Offset(20f, 20f))
            moveTo(to)
            release()
        }
        waitForIdle()

        assertOrder("task-t3", "task-t0")
    }

    @Test
    fun theOrderOfTheMaterialsIsTheSameWhenTheAppIsOpenedAgain() {
        listOf(1000, 800, 380).forEach { width ->
            memory.chosen.clear()
            val materials = mutableListOf(material(1, "10. Derivadas"), material(2, "2. Limites"))
            fun ComposeUiTest.openLibrary() {
                show(
                    ScriptedCore(ScriptedStudy(cards(1)), library = ScriptedLibrary(materials)),
                    width = width,
                    memory = memory,
                )
                goTo(Section.BIBLIOTECA)
                waitForIdle()
            }
            runComposeUiTest {
                openLibrary()
                press("materials-sort")
                press("materials-sort-${MaterialOrder.NAME.ordinal}")
            }
            runComposeUiTest {
                openLibrary()
                // Covers sit side by side or one under the other, as the width allows.
                val (first, second) = listOf(2, 1).map {
                    onNodeWithTag("more-material-$it").fetchSemanticsNode().positionInWindow
                }
                check(first.y < second.y || (first.y == second.y && first.x < second.x)) { "$width: $first $second" }
            }
        }
    }
}
