/*
 * Filename: ReviewSpikeTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import kotlin.test.Test
import kotlin.test.assertEquals

/** The rating every card of the fictitious workspace starts with. */
private const val ORIGINAL = "2026-12-01T10:00:00.000Z"

class ReviewSpikeTest {
    @Test
    fun bothReviewsStayAndTheLatestOneSchedulesTheCard() {
        for (later in listOf("pc", "tablet")) {
            eitherFirst(
                arrange = { pc, tablet ->
                    (if (later == "pc") pc else tablet).clockOff(1)
                    pc.db.review(pc.db.firstCard(), "pc")
                    tablet.db.review(tablet.db.firstCard(), "tablet")
                },
                check = { pc, tablet ->
                    for (replica in listOf(pc, tablet)) {
                        assertEquals(listOf<Any?>(ORIGINAL, "pc", "tablet"), replica.db.history())
                        assertEquals(later, replica.db.schedule())
                        assertEquals(emptyList(), replica.db.losers(), "a schedule is not a lost version")
                    }
                },
            )
        }
    }

    @Test
    fun aCardRatedForTheFirstTimeOnBothSidesGetsOneSchedule() = twoDevices { pc, tablet ->
        pc.db.undoLastReview()
        settle(pc, tablet)
        tablet.clockOff(1)
        pc.db.review(pc.db.firstCard(), "pc")
        tablet.db.review(tablet.db.firstCard(), "tablet")

        settle(pc, tablet)

        assertConverged(pc, tablet)
        assertEquals(listOf<Any?>("pc", "tablet"), pc.db.history())
        assertEquals("tablet", pc.db.schedule())
    }

    @Test
    fun ratingAfterTheMaterialWasDeletedAndUsedElsewhereIsNotOverwritten() = eitherFirst(
        arrange = { pc, tablet ->
            pc.db.run("DELETE FROM material")
            tablet.clockOff(1)
            tablet.db.run("UPDATE item SET payload_json = 'usado no tablet' WHERE id = $FIRST_CARD")
            pc.clockOff(2)
            pc.db.review(pc.db.firstCard(), "revisado por último")
            pc.db.run("UPDATE item SET status = 'discarded' WHERE id = $FIRST_CARD")
        },
        check = { pc, tablet ->
            for (replica in listOf(pc, tablet)) {
                assertEquals("revisado por último", replica.db.schedule())
                assertEquals("discarded", replica.db.value("SELECT status FROM item WHERE id = $FIRST_CARD"))
                assertEquals(1L, replica.db.value("SELECT COUNT(*) FROM item WHERE chunk_id IS NOT NULL"))
            }
        },
    )

    @Test
    fun theUndoOfTodayTakesBackWhatArrivedLast() = twoDevices { pc, tablet ->
        tablet.db.review(tablet.db.firstCard(), "tablet")
        pc.clockOff(1)
        pc.db.review(pc.db.firstCard(), "pc")
        settle(pc, tablet)

        pc.db.undoLastReview()

        // The rating made here, and last, is still there: the product has to choose by time, not by local number.
        assertEquals(listOf<Any?>(ORIGINAL, "pc"), pc.db.history())
    }
}
