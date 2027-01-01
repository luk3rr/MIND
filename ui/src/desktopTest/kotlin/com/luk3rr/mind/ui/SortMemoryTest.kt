/*
 * Filename: SortMemoryTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.planning.PlanSort
import com.luk3rr.mind.ui.app.BookOrder
import com.luk3rr.mind.ui.app.MaterialOrder
import com.luk3rr.mind.ui.app.MaterialSorting
import com.luk3rr.mind.ui.app.PlanningModel
import kotlin.test.Test
import kotlin.test.assertEquals

/** Each new model over the same memory stands for the app closed and opened again. */
class SortMemoryTest {
    private val memory = Prefs()

    private fun planning() = PlanningModel(ScriptedPlanning(), memory = memory)

    @Test
    fun theOrderOfTheCardsIsKeptBetweenRuns() {
        PlanSort.entries.forEach { sort ->
            planning().sortBy(sort)
            assertEquals(sort, planning().sort)
        }
    }

    @Test
    fun theOrderOfTheMaterialsIsKeptBetweenRuns() {
        MaterialOrder.entries.forEach { order ->
            MaterialSorting(memory).orderBy(order)
            assertEquals(order, MaterialSorting(memory).order)
        }
    }

    @Test
    fun anOrderThatIsNoLongerOfferedGivesTheDefault() {
        listOf("plan.sort", "materials.order", "acervo.order").forEach { memory.chosen[it] = "GONE" }

        assertEquals(PlanSort.MANUAL, planning().sort)
        assertEquals(MaterialOrder.RECENT, MaterialSorting(memory).order)
        assertEquals(BookOrder.NAME, BookOrder.of(memory.preference("acervo.order")))
    }
}
