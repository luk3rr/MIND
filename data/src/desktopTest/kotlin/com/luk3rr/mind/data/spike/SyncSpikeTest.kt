/*
 * Filename: SyncSpikeTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val KEY = "ws-1"

private fun SQLiteConnection.counts(): Map<String, Any?> =
    SYNCED.associate { it.name to value("SELECT COUNT(*) FROM ${it.name}") }

private fun converted(): File = currentWorkspace().also { file -> openDatabase(file).use { it.convertForSync(KEY) } }

private fun twoDevices(block: (Replica, Replica) -> Unit) {
    val base = converted()
    Replica("pc", base).use { pc -> Replica("tablet", base).use { tablet -> block(pc, tablet) } }
}

class SyncSpikeTest {
    @Test
    fun convertingKeepsEveryRowAndReference() {
        val file = currentWorkspace()
        openDatabase(file).use { db ->
            val before = db.counts()
            db.convertForSync(KEY)
            assertEquals(before, db.counts())
            assertEquals(emptyList(), db.rows("PRAGMA foreign_key_check"))
            assertEquals("ok", db.value("PRAGMA integrity_check"))
            SYNCED.forEach { assertEquals(0L, db.value("SELECT COUNT(*) FROM ${it.name} WHERE uid IS NULL"), it.name) }
            assertEquals(emptyList(), db.changesSince(0), "what already existed is not sent again")
        }
    }

    @Test
    fun twoCopiesConvertedApartAgreeOnTheIdentityOfTheRows() {
        val file = currentWorkspace()
        val copy = file.copyTo(File(file.parentFile, "copy.db"))
        val contents = listOf(file, copy).map { each ->
            openDatabase(each).use {
                it.convertForSync(KEY)
                it.contents()
            }
        }
        assertEquals(contents[0], contents[1])
    }

    @Test
    fun whatEachDeviceCreatesAppearsOnBoth() = twoDevices { pc, tablet ->
        pc.db.study("Mitocôndria", "Citologia")
        tablet.db.study("Constituição", "Direito")
        // The same local numbers now name different things on each side.
        assertEquals(pc.db.value("SELECT MAX(id) FROM item"), tablet.db.value("SELECT MAX(id) FROM item"))

        settle(pc, tablet)

        assertEquals(pc.db.contents(), tablet.db.contents())
        for (replica in listOf(pc, tablet)) {
            assertEquals(3L, replica.db.value("SELECT COUNT(*) FROM item"))
            assertEquals(3L, replica.db.value("SELECT COUNT(*) FROM card_state"))
            assertEquals(emptyList(), replica.db.rows("PRAGMA foreign_key_check"))
            assertCitationsPointAtTheirText(replica.db)
        }
    }

    @Test
    fun topicsWithTheSameNameBecomeOne() = twoDevices { pc, tablet ->
        pc.db.study("Mitocôndria", "Citologia")
        tablet.db.study("Ribossomo", "citologia")

        settle(pc, tablet)

        assertEquals(pc.db.contents(), tablet.db.contents())
        for (replica in listOf(pc, tablet)) {
            assertEquals(1L, replica.db.value("SELECT COUNT(*) FROM topic WHERE lower(name) = 'citologia'"))
            val items = replica.db.value(
                "SELECT COUNT(*) FROM item i JOIN topic t ON t.id = i.topic_id WHERE lower(t.name) = 'citologia'",
            )
            assertEquals(2L, items)
        }
    }

    @Test
    fun exchangingAgainChangesNothing() = twoDevices { pc, tablet ->
        pc.db.study("Mitocôndria", "Citologia")
        settle(pc, tablet)
        val settled = tablet.db.contents()
        assertEquals(0, tablet.db.merge(pc.db.changesSince(0), "pc"))
        assertEquals(settled, tablet.db.contents())
        assertNull(tablet.db.value("SELECT 1 FROM item GROUP BY uid HAVING COUNT(*) > 1"))
    }

    private fun assertCitationsPointAtTheirText(db: SQLiteConnection) {
        val wrong = db.value(
            "SELECT COUNT(*) FROM chat_message m, json_each(m.citations_json) c LEFT JOIN chunk k " +
                "ON k.id = json_extract(c.value, '$.chunkId') " +
                "WHERE k.id IS NULL OR m.question != 'O que é ' || replace(k.text, 'Texto sobre ', '') || '?'",
        )
        assertEquals(0L, wrong)
    }
}
