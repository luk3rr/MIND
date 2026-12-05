/*
 * Filename: ExchangeStateTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import com.luk3rr.mind.core.sync.CLOCK_TOLERANCE_MS
import com.luk3rr.mind.core.sync.LogPosition
import com.luk3rr.mind.data.ChangeWriter
import com.luk3rr.mind.data.writableDriver
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val DAY_MS = 86_400_000L
private const val AHEAD = "SELECT count(*) FROM change WHERE stamp > "
private const val RENAME = "UPDATE material SET title = 'Renamed' WHERE title = 'Shared'"
private const val TITLES = "SELECT title FROM material ORDER BY title"

/** What a database remembers around the merge itself: the clock, where to read a peer from and the copy kept. */
class ExchangeStateTest {
    private val root = Files.createTempDirectory("mind-exchange-state").toFile()
    private val base = Replica(root, "base").also { it.study("Shared") }
    private val pc = Replica(root, "pc", base.database)
    private val tablet = Replica(root, "tablet", base.database)

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun Replica.ahead() = text("$AHEAD${now + CLOCK_TOLERANCE_MS}").toInt()

    private fun Replica.merging(other: Replica, keepCopy: (String) -> Unit) = writableDriver(database.path).use {
        val theirs = other.everything()
        RowExchange(it, WORKSPACE_RULES, ChangeWriter(device) { now }, keepCopy).merge(theirs)
    }

    @Test
    fun whatWasWrittenUnderADateAheadComesBackToThePresent() {
        val right = pc.now
        pc.now = right + DAY_MS
        pc.sql(RENAME)
        pc.now = right
        assertEquals(1, pc.ahead())

        pc.exchange { it.repairClock() }
        assertEquals(0, pc.ahead())
        pc.sql("INSERT INTO topic (name) VALUES ('Later')")
        assertEquals(0, pc.ahead())
    }

    @Test
    fun aStampAheadThatCameFromAnotherDeviceComesBackTooAndKeepsItsWriter() {
        pc.now += DAY_MS
        pc.sql(RENAME)
        tablet.pull(pc)
        assertEquals(1, tablet.ahead())

        tablet.exchange { it.repairClock() }
        assertEquals(0, tablet.ahead())
        assertEquals("pc", tablet.text("SELECT device FROM change WHERE entity = 'material'"))
    }

    @Test
    fun aStampWithinTheToleranceStays() {
        val right = pc.now
        pc.now = right + CLOCK_TOLERANCE_MS / 2
        pc.sql(RENAME)
        pc.now = right
        val written = pc.text("SELECT stamp FROM change WHERE entity = 'material'")
        pc.exchange { it.repairClock() }
        assertEquals(written, pc.text("SELECT stamp FROM change WHERE entity = 'material'"))
    }

    @Test
    fun aWholeCopyAndItsSourceReadEachOtherFromWhereItWasBorn() {
        val source = pc.exchange { it.head() }
        val copy = Replica(root, "copy", pc.database)
        copy.exchange { it.adopt(LogPosition(source.logId, source.lastSeq)) }
        val born = copy.exchange { it.head() }

        assertEquals(source.lastSeq, copy.exchange { it.resume(source) })
        assertEquals(born.lastSeq, pc.exchange { it.resume(born) })
        assertFalse(copy.exchange { it.pending(source) })
        assertFalse(pc.exchange { it.pending(born) })

        pc.sql(RENAME)
        assertTrue(pc.exchange { it.pending(born) })
    }

    @Test
    fun aCopyIsKeptOnlyBeforeSomethingHereIsChanged() {
        var copies = 0
        pc.study("Algebra")
        tablet.merging(pc) { copies++ }
        assertEquals(0, copies)

        pc.sql(RENAME)
        tablet.merging(pc) { copies++ }
        assertEquals(1, copies)
        tablet.merging(pc) { copies++ }
        assertEquals(1, copies)
    }

    @Test
    fun withoutTheCopyNothingIsChanged() {
        pc.sql(RENAME)
        val before = tablet.texts(TITLES)
        assertFails { tablet.merging(pc) { error("no room") } }
        assertEquals(before, tablet.texts(TITLES))
    }
}
