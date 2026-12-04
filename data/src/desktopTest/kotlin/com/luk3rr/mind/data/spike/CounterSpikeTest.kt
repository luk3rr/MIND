/*
 * Filename: CounterSpikeTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import kotlin.test.Test
import kotlin.test.assertEquals

/** `approved`, `approved_unedited` and `discarded_review` of the generation made by [generate]. */
private fun SQLiteConnection.reviewed(): List<Any?> = rows(
    "SELECT ${COUNTERS.joinToString()} FROM generation_run WHERE kind = 'card'",
).single().values.toList()

private fun SQLiteConnection.drafts(): List<Int> =
    rows("SELECT i.id FROM item i JOIN generation_run r ON r.id = i.run_id WHERE r.kind = 'card' ORDER BY i.uid")
        .map { (it.getValue("id") as Long).toInt() }

/** Two devices that already share a generation with three drafts. */
private fun sharedDrafts(block: (Replica, Replica) -> Unit) = twoDevices { pc, tablet ->
    pc.db.generate(3)
    settle(pc, tablet)
    block(pc, tablet)
}

private fun assertReviewed(expected: List<Long>, vararg replicas: Replica) =
    replicas.forEach { assertEquals<List<Any?>>(expected, it.db.reviewed(), it.device) }

class CounterSpikeTest {
    @Test
    fun convertingKeepsTheCountersOfWhatAlreadyExists() {
        val file = currentWorkspace()
        openDatabase(file).use { db ->
            val (first, second, third) = db.generate(3)
            db.rewrite(first, "editado antes")
            db.approve(first)
            db.approve(second)
            db.rewrite(second, "editado depois")
            db.discard(third)
            val before = db.reviewed()

            db.convertForSync(KEY)
            db.recount()

            assertEquals(listOf<Any?>(2L, 1L, 1L), before)
            assertEquals(before, db.reviewed())
        }
    }

    @Test
    fun whatIsReviewedOnEitherSideIsCountedOnBoth() = sharedDrafts { pc, tablet ->
        val (first, second, third) = pc.db.drafts()
        pc.db.approve(first)
        pc.db.rewrite(first, "editado depois de aprovar")
        val there = tablet.db.drafts()
        tablet.db.rewrite(there[1], "editado antes de aprovar")
        tablet.db.approve(there[1])
        tablet.db.discard(there[2])

        settle(pc, tablet)

        assertConverged(pc, tablet)
        assertReviewed(listOf(2, 1, 1), pc, tablet)
        assertEquals(emptyList(), pc.db.losers() + tablet.db.losers(), "counting is not a conflict")
        assertEquals(listOf(first, second, third), pc.db.drafts())
    }

    @Test
    fun theSameDraftReviewedTwiceIsCountedOnce() = sharedDrafts { pc, tablet ->
        pc.db.approve(pc.db.drafts()[0])
        tablet.clockOff(1)
        tablet.db.discard(tablet.db.drafts()[0])

        settle(pc, tablet)

        assertConverged(pc, tablet)
        assertReviewed(listOf(0, 0, 1), pc, tablet)
    }

    @Test
    fun restoringALostVersionCountsItAgain() = sharedDrafts { pc, tablet ->
        pc.db.approve(pc.db.drafts()[0])
        tablet.clockOff(1)
        tablet.db.discard(tablet.db.drafts()[0])
        settle(pc, tablet)
        tablet.clockOff(0)

        pc.db.restore(pc.db.losers().single())
        settle(pc, tablet)

        assertConverged(pc, tablet)
        assertReviewed(listOf(1, 1, 0), pc, tablet)
    }
}
