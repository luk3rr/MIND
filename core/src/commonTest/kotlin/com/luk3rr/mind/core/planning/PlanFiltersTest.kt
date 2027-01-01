/*
 * Filename: planning/PlanFiltersTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.collections.CollectionRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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
                    copy(parent = TaskRef("pai", "pai"), due = DueView("2026-01-01", true))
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
            listOf(task("futura") { copy(tags = listOf("prova"), due = DueView("2099-01-01", false)) }),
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
        assertEquals(listOf("filha"), found(PlanFilter(due = DueFilter.OVERDUE)))
        assertEquals(listOf("futura"), found(PlanFilter(due = DueFilter.UPCOMING)))
        assertEquals(listOf("pai", "andando"), found(PlanFilter(due = DueFilter.NONE)))
        assertEquals(listOf("filha"), found(PlanFilter(parentUid = "pai")))
    }

    @Test
    fun aCollectionKeepsTheSubjectsOfItsWorkspacesAndCombinesWithTheOthers() {
        val inCollection = PLAN.copy(
            queue = listOf(FIRST.copy(collectionUids = setOf("c1"))) + PLAN.queue.drop(1),
            collections = listOf(CollectionRef("c1", "Concurso A", setOf("w1"))),
        )
        fun foundIn(filter: PlanFilter) = inCollection.placedTasks().filter(filter::matches).map { it.task.uid }

        assertEquals(listOf("pai", "filha", "andando", "antiga"), foundIn(PlanFilter(collectionUid = "c1")))
        assertEquals(emptyList(), foundIn(PlanFilter(collectionUid = "other")))
        assertEquals(listOf("andando"), foundIn(PlanFilter(collectionUid = "c1", lane = "Fazendo")))
        assertEquals(foundIn(PlanFilter()), inCollection.placedTasks().map { it.task.uid })
        assertEquals(PlanFilter(), PlanFilter(collectionUid = "gone").within(inCollection))
        assertEquals(PlanFilter(collectionUid = "c1"), PlanFilter(collectionUid = "c1").within(inCollection))
    }

    @Test
    fun filtersCombine() {
        assertEquals(listOf("futura"), found(PlanFilter(tag = "prova", due = DueFilter.UPCOMING)))
        assertEquals(emptyList(), found(PlanFilter(subjectUid = "a", due = DueFilter.UPCOMING)))
    }

    @Test
    fun theChoicesAreWhatThePlanningHasAndAGoneChoiceStopsFiltering() {
        val options = PLAN.filterOptions()

        assertEquals(listOf("A fazer", "Fazendo", "Feito"), options.lanes)
        assertEquals(listOf("base", "Prova"), options.tags)
        assertEquals(listOf("pai"), options.parents.map { it.uid })
        val gone = PlanFilter("z", "Nada", "nada", due = DueFilter.NONE, parentUid = "andando")
        assertEquals(PlanFilter(due = DueFilter.NONE), gone.within(PLAN))
        val there = PlanFilter("b", "feito", "Base", due = DueFilter.NONE, parentUid = "pai")
        assertEquals(there, there.within(PLAN))
    }

    @Test
    fun aCategoryKeepsTheTasksThatHaveItAndCombinesWithTheOthers() {
        val marked = SubjectView(
            "m",
            "M",
            null,
            current = false,
            lanes = listOf(
                LaneView(
                    "l",
                    "A fazer",
                    LaneState.TODO,
                    listOf(
                        task("uma") { copy(markers = setOf("t")) },
                        task("duas") { copy(markers = setOf("t", "q"), tags = listOf("base")) },
                        task("nenhuma"),
                    ),
                ),
            ),
        )
        val plan = PlanView(queue = listOf(marked), markers = listOf(MarkerView("t", "Teoria")))
        fun foundIn(filter: PlanFilter) = plan.placedTasks().filter(filter::matches).map { it.task.uid }

        assertEquals(listOf("uma", "duas"), foundIn(PlanFilter(markerUid = "t")))
        assertEquals(listOf("duas"), foundIn(PlanFilter(markerUid = "q")))
        assertEquals(listOf("duas"), foundIn(PlanFilter(markerUid = "t", tag = "base")))
        assertEquals(PlanFilter(markerUid = "t"), PlanFilter(markerUid = "t").within(plan))
        assertEquals(PlanFilter(), PlanFilter(markerUid = "gone").within(plan))
    }

    @Test
    fun aBoardKeepsEveryLaneAndIgnoresWhereTheTasksAre() {
        fun onBoard(filter: PlanFilter, typed: String = "") =
            FIRST.foundLanes(filter, PlanSearch(typed)).map { lane -> lane.tasks.map { it.uid } }

        val elsewhere = PlanFilter(subjectUid = "b", lane = "Feito", collectionUid = "c")
        assertEquals(FIRST.lanes.map { lane -> lane.tasks.map { it.uid } }, onBoard(elsewhere))
        assertEquals(listOf(listOf("pai"), emptyList(), emptyList()), onBoard(PlanFilter(tag = "prova")))
        assertEquals(listOf(emptyList(), listOf("andando"), emptyList()), onBoard(PlanFilter(), "andando"))
        assertEquals(listOf("prova"), PLAN.filterOptions(SECOND).tags)
    }

    @Test
    fun theProgressCountsTasksByTheStateOfTheirLanes() {
        assertEquals(Progress(done = 1, doing = 1, total = 4), FIRST.progress)
    }
}

class PlanSortTest {
    private fun card(uid: String, due: String?, created: String) =
        task(uid) { copy(due = due?.let { DueView(it, false) }, createdAt = created) }

    private val cards = listOf(
        card("sem", null, "2026-01-03"),
        card("tarde", "2026-03-01", "2026-01-01"),
        card("cedo", "2026-02-01", "2026-01-02"),
        card("empate", "2026-02-01", "2026-01-02"),
    )

    private fun sorted(sort: PlanSort) = cards.inOrderOf(sort) { it }.map { it.uid }

    @Test
    fun eachOrderSortsByItsDateAndKeepsTheManualOrderOfTies() {
        assertEquals(listOf("sem", "tarde", "cedo", "empate"), sorted(PlanSort.MANUAL))
        assertEquals(listOf("cedo", "empate", "tarde", "sem"), sorted(PlanSort.DUE_SOONEST))
        assertEquals(listOf("tarde", "cedo", "empate", "sem"), sorted(PlanSort.DUE_LATEST))
        assertEquals(listOf("sem", "cedo", "empate", "tarde"), sorted(PlanSort.NEWEST))
        assertEquals(listOf("tarde", "cedo", "empate", "sem"), sorted(PlanSort.OLDEST))
    }

    private fun byName(sort: PlanSort, vararg titles: String) =
        titles.map { task(it) { copy(title = it) } }.inOrderOf(sort) { it }.map { it.title }

    @Test
    fun namesThatStartWithNumbersGoByTheValueOfTheNumbers() {
        val expected = listOf("1. Conjuntos", "2. Limites", "10. Derivadas", "11. Integrais")
        assertEquals(expected, byName(PlanSort.NAME, "10. Derivadas", "2. Limites", "11. Integrais", "1. Conjuntos"))
        assertEquals(expected.reversed(), byName(PlanSort.NAME_REVERSED, *expected.toTypedArray()))
    }

    @Test
    fun namesIgnoreCaseAndAccentsAndNumbersComeBeforeLetters() {
        val expected = listOf("3. Vetores", "álgebra", "Biologia", "ética", "Física", "Lista 2", "Lista 10")
        assertEquals(expected, byName(PlanSort.NAME, *expected.reversed().toTypedArray()))
    }

    @Test
    fun cardsOfTheSameNameKeepTheManualOrderBothWays() {
        val twins = listOf("b" to "Aula", "a" to "Aula").map { (uid, name) -> task(uid) { copy(title = name) } }
        listOf(PlanSort.NAME, PlanSort.NAME_REVERSED).forEach { sort ->
            assertEquals(listOf("b", "a"), twins.inOrderOf(sort) { it }.map { it.uid })
        }
    }
}

class PlanSearchTest {
    private val task = TaskView(
        "t",
        "s",
        "l",
        "Resumo de Genética",
        markers = setOf("m"),
        tags = listOf("Revisão"),
        id = "PORT-12",
        formerIds = listOf("BIO-3"),
    )
    private val markers = listOf(MarkerView("m", "Teoria"))

    private fun finds(typed: String) = PlanSearch(typed, markers).finds(task)

    @Test
    fun aTaskIsFoundByItsNameIdentifiersTagsAndMarkers() {
        listOf("genetica", "RESUMO gen", "port-12", "[PORT-12]", "bio-3", "#revisao", "revisão", "teoria")
            .forEach { assertTrue(finds(it), it) }
        listOf("fisica", "#genetica", "port-13", "resumo fisica").forEach { assertFalse(finds(it), it) }
    }

    @Test
    fun aSubjectIsFoundByItsName() {
        val subject = SubjectView("s", "Raciocínio Lógico", null, false)
        assertTrue(PlanSearch("logico").finds(subject))
        assertFalse(PlanSearch("#logico").finds(subject))
        assertFalse(PlanSearch("  ").active)
    }

    @Test
    fun theTagsToFilterByAreInTheNaturalOrderOfTheirNames() {
        val tasks =
            listOf(task("a") { copy(tags = listOf("10. Dez", "2. Dois")) }, task("b") { copy(tags = listOf("1")) })
        val lanes = listOf(LaneView("l", "A fazer", LaneState.TODO, tasks))
        val plan = PlanView(queue = listOf(SubjectView("s", "S", null, current = true, lanes = lanes)))
        assertEquals(listOf("1", "2. Dois", "10. Dez"), plan.filterOptions().tags)
    }
}
