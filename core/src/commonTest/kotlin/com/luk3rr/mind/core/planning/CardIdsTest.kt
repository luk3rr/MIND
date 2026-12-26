/*
 * Filename: planning/CardIdsTest.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.data
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun PlanView.ids(subject: Int = 0) = queue[subject].tasks.map { "${it.id} ${it.title}" }

private fun PlanView.task(title: String) = subjects.flatMap { it.tasks }.first { it.title == title }

@Suppress("TooManyFunctions") // one test per behaviour
class CardIdsTest {
    private val planning = Planning()

    private suspend fun add(title: String, subject: Int = 0): PlanView {
        val plan = planning.api.load().data()
        planning.now += 1
        val target = plan.queue[subject]
        return planning.api.createTask(TaskDraft(target.uid, target.lanes[0].uid, title)).data()
    }

    private suspend fun prefix(text: String, subject: Int = 0): Result<PlanView> =
        planning.api.setPrefix(planning.api.load().data().queue[subject].uid, text)

    @Test
    fun aPrefixNumbersTheCardsThereAreAndTheNewOnesInTheOrderTheyWereMade() = runTest {
        planning.queueOf("Português")
        add("um")
        add("dois")
        assertNull(planning.api.load().data().task("um").id)

        assertEquals(listOf("PORT-1 um", "PORT-2 dois"), prefix(" port ").data().ids())
        assertEquals(listOf("PORT-1 um", "PORT-2 dois", "PORT-3 três"), add("três").ids())
    }

    @Test
    fun aNumberIsNeverGivenAgain() = runTest {
        planning.queueOf("Português")
        prefix("PORT")
        add("um")
        val plan = add("dois")
        planning.api.deleteTask(plan.task("dois").uid).data()

        assertEquals(listOf("PORT-1 um", "PORT-3 três"), add("três").ids())
    }

    @Test
    fun archivedCardsAreNotNumberedUntilTheyComeBackAndKeepTheNumberTheyHad() = runTest {
        planning.queueOf("Português")
        val before = add("velho")
        planning.api.archiveTask(before.task("velho").uid).data()
        add("um")
        prefix("PORT")
        val plan = add("dois")
        assertEquals(listOf("PORT-1 um", "PORT-2 dois"), plan.ids())

        planning.api.archiveTask(plan.task("um").uid).data()
        assertEquals(plan.task("um").uid, planning.api.load().data().archivedIds["PORT-1"])
        assertEquals("PORT-1", planning.api.restoreTask(plan.task("um").uid).data().plan.task("um").id)
        assertEquals("PORT-3", planning.api.restoreTask(before.task("velho").uid).data().plan.task("velho").id)
    }

    @Test
    fun changingThePrefixRenamesEveryIdAndBlankTakesThemAway() = runTest {
        planning.queueOf("Português", "Economia")
        prefix("PORT")
        add("um")

        assertEquals(listOf("INV-1 um"), prefix("INV").data().ids())
        assertNull(prefix("").data().task("um").id)
        // The number stays, and the old prefix is free for another board.
        prefix("INV", subject = 1).data()
        assertIs<Result.Fail>(prefix("inv"))
        assertEquals(listOf("PORT-1 um"), prefix("PORT").data().ids())
    }

    @Test
    fun aPrefixHasAFormatAndBelongsToOneSubject() = runTest {
        planning.queueOf("Português", "Economia")
        prefix("PORT").data()

        listOf("P", "1AB", "PO RT", "PORTUGUESES", "ÇA", "A-B").forEach {
            assertIs<Result.Fail>(prefix(it, subject = 1), it)
        }
        val taken = assertIs<Result.Fail>(prefix("port", subject = 1))
        assertTrue("Português" in taken.error.message)
    }

    @Test
    fun aCardMovedToAnotherBoardGetsANewIdAndKeepsTheOldOne() = runTest {
        planning.queueOf("Português", "Economia")
        prefix("PORT")
        prefix("ECON", subject = 1)
        add("de economia", subject = 1)
        var plan = add("um")
        val moved = plan.task("um").uid
        val economy = plan.queue[1]

        plan = planning.api.editTask(moved, TaskDraft(economy.uid, economy.lanes[0].uid, "um")).data()

        assertEquals("ECON-2", plan.task("um").id)
        assertEquals(listOf("PORT-1"), plan.task("um").formerIds)
        assertEquals(listOf("PORT-2 dois"), add("dois").ids())
    }

    @Test
    fun aRestoredSubjectKeepsItsPrefixAndNumbers() = runTest {
        planning.queueOf("Português")
        prefix("PORT")
        val subject = add("um").queue[0].uid
        planning.api.deleteSubject(subject).data()

        val back = planning.api.restoreSubject(subject).data().plan

        assertEquals(listOf("PORT-1 um"), back.ids())
    }

    @Test
    fun theRuleSettlesARepeatedNumberAndARepeatedPrefixByAge() {
        fun subject(uid: String, createdAt: String) =
            SubjectRow(uid, uid, uid, null, null, null, false, "PORT", createdAt)

        fun task(uid: String, createdAt: String, number: Int?, subject: String = "old") =
            TaskRow(uid, subject, "l", uid, uid, number = number, createdAt = createdAt)

        val rows = PlanRows(
            subjects = listOf(subject("new", "2"), subject("old", "1")),
            tasks = listOf(task("later", "3", 1), task("first", "1", 1), task("none", "2", null)),
        )

        val numbering = CardIds.settle(rows)

        assertEquals(listOf("new"), numbering.clearedPrefixes)
        assertEquals(mapOf("none" to 2, "later" to 3), numbering.numbers)
    }
}
