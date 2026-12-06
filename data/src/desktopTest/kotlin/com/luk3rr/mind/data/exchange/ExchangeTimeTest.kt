/*
 * Filename: ExchangeTimeTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import com.luk3rr.mind.core.sync.Merged
import com.luk3rr.mind.data.fillLarge
import com.luk3rr.mind.data.frozenMigrations
import com.luk3rr.mind.data.migrateFile
import com.luk3rr.mind.data.scratchFolder
import com.luk3rr.mind.data.writableDriver
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

private val FIRST_LIMIT = 60.seconds
private val NIGHT_LIMIT = 5.seconds
private val QUIET_LIMIT = 1.seconds

/** The 5 s from a write to the other device, less the 2 s a live exchange waits for the writing to go quiet. */
private val LIVE_LIMIT = 3.seconds

/** What it costs to see whether there is something to tell a device that has everything. */
private val LOOK_LIMIT = 50.milliseconds
private const val LOOKS = 5

private const val REVIEWED = 150
private const val OTHER = 50
private const val AT = "'2026-03-09T00:00:00.000Z', '2026-03-09'"

/** A night of study, about four hundred changes, on the cards after [skipped]. */
private fun Replica.night(skipped: Int) {
    val cards = "SELECT item_id FROM card_state ORDER BY item_id LIMIT $REVIEWED OFFSET $skipped"
    sql(
        "INSERT INTO review_log (item_id, rating, reviewed_at, day) SELECT item_id, 3, $AT FROM ($cards)",
        "UPDATE card_state SET reps = reps + 1 WHERE item_id IN ($cards)",
        "INSERT INTO attempt (item_id, answer, correct, answered_at, day) " +
            "SELECT id, 'A', 1, $AT FROM item ORDER BY id LIMIT $OTHER OFFSET $skipped",
        "UPDATE item SET edited = 1, source_title = '$device' " +
            "WHERE id IN (SELECT id FROM item ORDER BY id LIMIT $OTHER OFFSET $skipped)",
    )
}

/** What an exchange takes on a large workspace, with the copy kept before it changes anything. */
class ExchangeTimeTest {
    private fun Replica.take(other: Replica, copy: File?): Duration = measureTime {
        if (copy != null) writableDriver(database.path).use { it.execute(null, "VACUUM INTO '${copy.path}'", 0) }
        val merged = pull(other)
        assertTrue(merged is Merged.Whole, "$merged")
    }

    @Test
    fun aLargeWorkspaceExchangesInTime() {
        val root = scratchFolder("mind-exchange-time")
        try {
            val shared = File(root, "shared/workspace.db")
            shared.parentFile.mkdirs()
            migrateFile(shared, frozenMigrations)
            fillLarge(shared)
            migrateFile(shared)
            val here = Replica(root, "here", shared)
            val there = Replica(root, "there", shared)
            here.night(skipped = 0)
            there.night(skipped = OTHER)

            val first = here.take(there, File(root, "first.db"))
            there.night(skipped = REVIEWED * 2)
            val night = here.take(there, File(root, "night.db"))
            val quiet = here.take(there, null)

            println("large workspace exchange: first $first, a night of study $night, nothing new $quiet")
            assertEquals("0", here.text("SELECT count(*) FROM pragma_foreign_key_check"))
            assertTrue(first <= FIRST_LIMIT, "first exchange in $first")
            assertTrue(night <= NIGHT_LIMIT, "a night of study in $night")
            assertTrue(quiet <= QUIET_LIMIT, "nothing new in $quiet")
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun aSingleWriteReachesTheOtherDeviceInTimeAndLookingForOneCostsLittle() {
        val root = scratchFolder("mind-exchange-live")
        try {
            val shared = File(root, "shared/workspace.db")
            shared.parentFile.mkdirs()
            migrateFile(shared, frozenMigrations)
            fillLarge(shared)
            migrateFile(shared)
            val here = Replica(root, "here", shared)
            val there = Replica(root, "there", shared)
            here.take(there, null)
            there.take(here, null)

            val peer = there.exchange { it.head() }
            val before = here.database.readBytes().contentHashCode()
            val look = (1..LOOKS).minOf { measureTime { assertEquals(false, here.exchange { it.pending(peer) }) } }
            assertEquals(before, here.database.readBytes().contentHashCode(), "looking wrote something")

            there.sql("UPDATE item SET edited = 1, source_title = 'there' WHERE id = (SELECT min(id) FROM item)")
            assertTrue(there.exchange { it.pending(here.exchange { head -> head.head() }) })
            val live = here.take(there, File(root, "live.db"))

            println("large workspace live: one write reaches the other in $live, looking for something to tell $look")
            assertTrue(live <= LIVE_LIMIT, "one write in $live")
            assertTrue(look <= LOOK_LIMIT, "looking in $look")
        } finally {
            root.deleteRecursively()
        }
    }
}
