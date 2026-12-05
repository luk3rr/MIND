/*
 * Filename: planning/PlanFiltersTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import kotlin.test.Test
import kotlin.test.assertEquals

private fun task(uid: String, change: TaskView.() -> TaskView = { this }) = TaskView(uid, "s", "l", uid).change()

private val FIRST = SubjectView(
    "a",
    "A",
    null,
    current = true,
    lanes = listOf(
        LaneView(
            "a0",
            "A fazer",
            LaneState.TODO,
            listOf(
                task("pai") { copy(children = 1, tags = listOf("Prova")) },
                task("filha") {
                    copy(parent = TaskRef("pai", "pai"), review = "ver", due = DueView("2026-01-01", true))
                },
            ),
        ),
        LaneView("a1", "Fazendo", LaneState.DOING, listOf(task("andando") { copy(tags = listOf("base")) })),
        LaneView(
            "a2",
            "Feito",
            LaneState.DONE,
            listOf(task("antiga") { copy(due = DueView("2026-01-01", overdue = false, passed = true)) }),
        ),
    ),
)

private val SECOND = SubjectView(
    "b",
    "B",
    null,
    current = false,
    lanes = listOf(
        LaneView(
            "b0",
            "a fazer",
            LaneState.TODO,
            listOf(task("futura") { copy(tags = listOf("prova"), review = "x", due = DueView("2099-01-01", false)) }),
        ),
    ),
)

private val PLAN = PlanView(queue = listOf(FIRST), concluded = listOf(SECOND))

private fun found(filter: PlanFilter) = PLAN.placedTasks().filter(filter::matches).map { it.task.uid }

class PlanFiltersTest {
    @Test
    fun eachFilterFindsItsTasksInEverySubject() {
        assertEquals(listOf("pai", "filha", "andando", "antiga", "futura"), found(PlanFilter()))
        assertEquals(listOf("futura"), found(PlanFilter(subjectUid = "b")))
        assertEquals(listOf("pai", "filha", "futura"), found(PlanFilter(lane = "A fazer")))
        assertEquals(listOf("pai", "futura"), found(PlanFilter(tag = "PROVA")))
        assertEquals(listOf("filha", "futura"), found(PlanFilter(reviewOnly = true)))
        assertEquals(listOf("filha"), found(PlanFilter(due = DueFilter.OVERDUE)))
        assertEquals(listOf("futura"), found(PlanFilter(due = DueFilter.UPCOMING)))
        assertEquals(listOf("pai", "andando"), found(PlanFilter(due = DueFilter.NONE)))
        assertEquals(listOf("filha"), found(PlanFilter(parentUid = "pai")))
    }

    @Test
    fun filtersCombine() {
        assertEquals(listOf("futura"), found(PlanFilter(tag = "prova", reviewOnly = true)))
        assertEquals(emptyList(), found(PlanFilter(subjectUid = "a", due = DueFilter.UPCOMING)))
    }

    @Test
    fun theChoicesAreWhatThePlanningHasAndAGoneChoiceStopsFiltering() {
        val options = PLAN.filterOptions()

        assertEquals(listOf("A fazer", "Fazendo", "Feito"), options.lanes)
        assertEquals(listOf("base", "Prova"), options.tags)
        assertEquals(listOf("pai"), options.parents.map { it.uid })
        val gone = PlanFilter("z", "Nada", "nada", reviewOnly = true, parentUid = "andando")
        assertEquals(PlanFilter(reviewOnly = true), gone.within(PLAN))
        val there = PlanFilter("b", "feito", "Base", due = DueFilter.NONE, parentUid = "pai")
        assertEquals(there, there.within(PLAN))
    }

    @Test
    fun theProgressCountsTasksByTheStateOfTheirLanes() {
        assertEquals(Progress(done = 1, doing = 1, total = 4), FIRST.progress)
    }
}
