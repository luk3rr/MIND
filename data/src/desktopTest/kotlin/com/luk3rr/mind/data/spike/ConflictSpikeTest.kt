/*
 * Filename: ConflictSpikeTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val CARD = "(SELECT MIN(id) FROM item)"

private fun SQLiteConnection.edit(front: String) = run("UPDATE item SET payload_json = ? WHERE id = $CARD", front)

private fun SQLiteConnection.front(): Any? = value("SELECT payload_json FROM item WHERE id = $CARD")

private fun SQLiteConnection.deleteMaterial() = run("DELETE FROM material")

private fun SQLiteConnection.count(table: String): Any? = value("SELECT COUNT(*) FROM $table")

private fun Replica.lost(): List<Any?> = db.losers().filter { it.table == "item" }.map { it.row["payload_json"] }

class ConflictSpikeTest {
    @Test
    fun theLatestEditWinsAndTheOtherCanBeRestored() = eitherFirst(
        arrange = { pc, tablet ->
            pc.db.edit("do pc")
            tablet.clockOff(1)
            tablet.db.edit("do tablet")
        },
        check = { pc, tablet ->
            assertEquals("do tablet", pc.db.front())
            assertEquals(listOf<Any?>("do pc"), pc.lost())
            assertEquals(emptyList(), tablet.lost())

            tablet.clockOff(0)
            assertTrue(pc.db.restore(pc.db.losers().single()))
            settle(pc, tablet)
            assertEquals("do pc", tablet.db.front())
            assertEquals(emptyList(), tablet.lost(), "restoring is not a new conflict")
        },
    )

    @Test
    fun editingWhatArrivedIsNotAConflict() = twoDevices { pc, tablet ->
        pc.db.edit("um")
        pc.db.edit("dois")
        settle(pc, tablet)
        tablet.db.edit("três")
        tablet.db.edit("quatro")
        settle(pc, tablet)
        pc.db.edit("cinco")
        settle(tablet, pc)

        assertEquals("cinco", tablet.db.front())
        assertEquals(emptyList(), pc.db.losers() + tablet.db.losers())
        assertConverged(pc, tablet)
    }

    @Test
    fun aClockAheadDoesNotBeatAnEditThatSawIt() = twoDevices { pc, tablet ->
        pc.clockOff(60)
        pc.db.edit("relógio adiantado")
        settle(pc, tablet)
        tablet.db.edit("feita depois")
        settle(pc, tablet)

        assertEquals("feita depois", pc.db.front())
        assertConverged(pc, tablet)
    }

    @Test
    fun aClockAheadWinsAnEditItNeverSaw() = eitherFirst(
        arrange = { pc, tablet ->
            pc.clockOff(60)
            pc.db.edit("relógio adiantado")
            tablet.db.edit("feita depois")
        },
        check = { pc, tablet ->
            assertEquals("relógio adiantado", tablet.db.front())
            assertEquals(listOf<Any?>("feita depois"), tablet.lost())
            assertEquals(emptyList(), pc.lost())
        },
    )

    @Test
    fun aDeleteAfterAnEditWinsAndKeepsTheEdit() = eitherFirst(
        arrange = { pc, tablet ->
            tablet.db.run("UPDATE chunk SET text = 'corrigido no tablet'")
            pc.clockOff(1)
            pc.db.deleteMaterial()
        },
        check = { pc, tablet ->
            for (replica in listOf(pc, tablet)) {
                assertEquals(0L, replica.db.count("material"))
                assertEquals(0L, replica.db.count("chunk"))
                assertEquals(1L, replica.db.count("item"), "cards stay, as the app does today")
            }
            val chunk = tablet.db.losers().single { it.table == "chunk" }
            assertEquals("corrigido no tablet", chunk.row["text"])
            assertFalse(tablet.db.restore(chunk), "its material has to come back first")
        },
    )

    @Test
    fun usingAMaterialAfterItWasDeletedBringsItBackWithItsLinks() = eitherFirst(
        arrange = { pc, tablet ->
            pc.db.deleteMaterial()
            tablet.clockOff(1)
            tablet.db.edit("estudado depois")
        },
        check = { pc, _ ->
            assertEquals(1L, pc.db.count("material"))
            assertEquals("estudado depois", pc.db.front())
            assertEquals(1L, pc.db.value("SELECT COUNT(*) FROM item WHERE chunk_id IS NOT NULL"))
            assertEquals(1L, pc.db.value("SELECT COUNT(*) FROM study_session WHERE material_id IS NOT NULL"))
            assertEquals(1L, pc.db.value("SELECT COUNT(*) FROM generation_run WHERE material_id IS NOT NULL"))
        },
    )

    @Test
    fun editingAMaterialAfterItWasDeletedBringsItsPartsBack() = eitherFirst(
        arrange = { pc, tablet ->
            pc.db.deleteMaterial()
            tablet.clockOff(1)
            tablet.db.run("UPDATE material SET title = 'renomeado depois'")
        },
        check = { pc, tablet ->
            for (replica in listOf(pc, tablet)) {
                assertEquals(1L, replica.db.count("chunk"))
                assertEquals(1L, replica.db.value("SELECT COUNT(*) FROM item WHERE chunk_id IS NOT NULL"))
                assertEquals(1L, replica.db.value("SELECT COUNT(*) FROM study_session WHERE material_id IS NOT NULL"))
            }
        },
    )

    @Test
    fun anAnswerCitingWhatTheOtherNeverSawKeepsItsCitation() = twoDevices { pc, tablet ->
        pc.db.study("Mitocôndria", "Citologia")
        pc.db.run("DELETE FROM material WHERE title = 'Mitocôndria'")

        settle(pc, tablet)

        assertConverged(pc, tablet)
    }

    @Test
    fun anUndoneReviewStaysUndone() = eitherFirst(
        arrange = { pc, _ -> pc.db.run("DELETE FROM review_log") },
        check = { pc, tablet ->
            assertEquals(0L, tablet.db.count("review_log"))
            assertEquals(emptyList(), pc.db.losers() + tablet.db.losers())
        },
    )
}
