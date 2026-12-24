/*
 * Filename: RowExchangeTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import com.luk3rr.mind.core.sync.Merged
import com.luk3rr.mind.data.scratchFolder
import kotlinx.serialization.json.JsonObject
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val LINKS = "SELECT m.title, c.text, t.name, o.payload_json FROM item i " +
    "INNER JOIN generation_run r ON r.id = i.run_id INNER JOIN material m ON m.id = r.material_id " +
    "LEFT JOIN chunk c ON c.id = i.chunk_id LEFT JOIN topic t ON t.id = i.topic_id " +
    "LEFT JOIN item o ON o.id = i.origin_item_id ORDER BY i.payload_json"

private const val CITED = "SELECT m.question, c.text, a.title FROM chat_message m " +
    "INNER JOIN chunk c ON c.id = json_extract(m.citations_json, '$[0].chunkId') " +
    "INNER JOIN material a ON a.id = json_extract(m.citations_json, '$[0].materialId') ORDER BY m.question"

/** The merge of one workspace changed apart on several devices. */
@Suppress("TooManyFunctions") // one test per behaviour
class RowExchangeTest {
    private val root = scratchFolder("mind-exchange")
    private val base = Replica(root, "base").also { it.study("Shared") }
    private val pc = Replica(root, "pc", base.database)
    private val tablet = Replica(root, "tablet", base.database)

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun assertSame(vararg replicas: Replica) =
        replicas.drop(1).forEach { assertEquals(replicas.first().content(), it.content(), it.device) }

    @Test
    fun everyColumnOfTheSyncedTablesIsClassified() {
        val noted = pc.texts("SELECT DISTINCT tbl_name FROM sqlite_master WHERE sql LIKE '%INSERT INTO change%'")
        assertEquals(noted.sorted(), WORKSPACE_RULES.map { it.table }.sorted())
        WORKSPACE_RULES.filter { it.table != "meta" }.forEach { rules ->
            val identity = when (val key = rules.identity) {
                is Identity.Own -> key.column
                is Identity.OfParent -> key.column
            }
            val known = rules.columns.map { it.name } + rules.local + identity
            assertEquals(
                pc.texts("SELECT name FROM pragma_table_info('${rules.table}') ORDER BY name"),
                known.sorted(),
                rules.table,
            )
        }
    }

    @Test
    fun whatEachSideCreatesReachesTheOtherWithItsReferences() {
        pc.study("Algebra")
        tablet.study("Botany")
        tablet.study("Cells")
        settle(pc, tablet)

        assertSame(pc, tablet)
        assertEquals(pc.texts(LINKS), tablet.texts(LINKS))
        assertTrue(tablet.texts(LINKS).contains("Algebra|∅|∅|{\"front\":\"Algebra\"}"))
        assertEquals(pc.texts(CITED), tablet.texts(CITED))
        assertEquals(4, pc.texts(CITED).size)
        assertNotEquals(pc.cited(), tablet.cited(), "the numbers are local to each copy")
    }

    @Test
    fun whatBelongsToTheDeviceDoesNotTravelAndIsNotErased() {
        pc.study("Algebra")
        tablet.pull(pc)
        assertEquals("∅", tablet.text("SELECT job_id FROM material WHERE title = 'Algebra'"))
        tablet.sql("UPDATE material SET title = 'Algebra II' WHERE title = 'Algebra'")
        pc.pull(tablet)
        assertEquals("7", pc.text("SELECT job_id FROM material WHERE title = 'Algebra II'"))
    }

    @Test
    fun theLaterWriteOfARowWinsOnBothSidesAndTheOtherIsSetAside() {
        pc.sql("UPDATE item SET payload_json = '{\"front\":\"from pc\"}' WHERE id = 1")
        tablet.now += 60_000
        tablet.sql("UPDATE item SET payload_json = '{\"front\":\"from tablet\"}' WHERE id = 1")
        settle(pc, tablet)

        assertSame(pc, tablet)
        assertEquals("{\"front\":\"from tablet\"}", pc.text("SELECT payload_json FROM item WHERE id = 1"))
        assertTrue(pc.text("SELECT values_json FROM sync_discarded").contains("from pc"))
        assertEquals(emptyList(), tablet.texts("SELECT values_json FROM sync_discarded"))
    }

    @Test
    fun aChangeThatSawTheOtherSetsNothingAside() {
        settle(pc, tablet)
        pc.sql("UPDATE item SET payload_json = '{\"front\":\"one\"}' WHERE id = 1")
        tablet.pull(pc)
        tablet.sql("UPDATE item SET payload_json = '{\"front\":\"two\"}' WHERE id = 1")
        pc.pull(tablet)
        assertEquals(emptyList(), pc.texts("SELECT values_json FROM sync_discarded"))
    }

    @Test
    fun drawingsOfBothSidesAddUpAndTheLaterWriteOfOneStays() {
        pc.study("Algebra")
        settle(pc, tablet)
        fun Replica.draw(uid: String) = sql(
            "INSERT INTO ink (uid, material_id, page, data, created_at) VALUES ('$uid', " +
                "${idOf("material", "title", "Algebra")}, 2, '$uid', '2026-03-10T00:00:00.000Z')",
        )
        pc.draw("from-pc")
        tablet.draw("from-tablet")
        settle(pc, tablet)
        assertSame(pc, tablet)
        assertEquals(listOf("from-pc", "from-tablet"), tablet.texts("SELECT uid FROM ink ORDER BY uid"))

        // Erased on one side and then brought back on the other: the undo, written later, stays.
        pc.sql("UPDATE ink SET deleted_at = '2026-03-11T00:00:00.000Z' WHERE uid = 'from-pc'")
        tablet.now += 60_000
        tablet.sql("UPDATE ink SET data = 'moved' WHERE uid = 'from-pc'")
        settle(pc, tablet)
        assertSame(pc, tablet)
        assertEquals("moved|∅", pc.text("SELECT data, deleted_at FROM ink WHERE uid = 'from-pc'"))
        assertEquals(emptyList(), pc.texts("SELECT values_json FROM sync_discarded"))
    }

    @Test
    fun deletingWinsOverALaterWrite() {
        pc.sql("UPDATE material SET deleted_at = '2026-03-10T00:00:00.000Z' WHERE id = 1")
        tablet.now += 60_000
        tablet.sql("UPDATE material SET title = 'Renamed', analyzed_at = '2026-03-11T00:00:00.000Z' WHERE id = 1")
        settle(pc, tablet)

        assertSame(pc, tablet)
        assertEquals(emptyList(), tablet.texts("SELECT title FROM live_material"))
        assertTrue(pc.text("SELECT values_json FROM sync_discarded").contains("Renamed"))
    }

    @Test
    fun whatCanBeMadeAgainFollowsTheLaterWrite() {
        pc.sql(
            "UPDATE card_state SET deleted_at = '2026-03-10T00:00:00.000Z'",
            "UPDATE image SET deleted_at = '2026-03-10T00:00:00.000Z'",
        )
        tablet.now += 60_000
        tablet.sql("UPDATE card_state SET due = '2026-04-01'", "UPDATE image SET bytes = 11")
        settle(pc, tablet)

        assertSame(pc, tablet)
        assertEquals("2026-04-01", pc.text("SELECT due FROM live_card_state"))
        assertEquals("11", pc.text("SELECT bytes FROM live_image"))
    }

    @Test
    fun reviewsOfBothSidesStayInTheHistory() {
        listOf(pc, tablet).forEach {
            it.sql(
                "INSERT INTO review_log (item_id, rating, reviewed_at, day) VALUES (1, 4, " +
                    "'2026-03-09T09:00:00.000Z', '2026-03-09')",
            )
        }
        settle(pc, tablet)
        assertEquals("3", pc.text("SELECT count(*) FROM live_review_log"))
        assertEquals("1", pc.text("SELECT count(*) FROM live_review_log WHERE device = 'tablet'"))
    }

    @Test
    fun aReviewThatSaysNowhereIsNotTakenAsMadeByWhoReceivesIt() {
        val old = Replica(root, "old")
        old.study("Old")
        old.sql("UPDATE review_log SET device = NULL")
        val new = Replica(root, "new")
        new.pull(old)
        assertEquals("", new.text("SELECT device FROM review_log"))
        old.pull(new)
        assertEquals("∅", old.text("SELECT device FROM review_log"))
        assertSame(old, new)
    }

    @Test
    fun exchangingAgainChangesNothingAndNothingComesBack() {
        settle(pc, tablet)
        pc.study("Algebra")
        val first = assertIs<Merged.Whole>(tablet.pull(pc))
        assertTrue(first.applied.isNotEmpty())
        val read = pc.exchange { it.cursor(tablet.exchange { t -> t.head() }.logId) }?.received
        assertEquals(emptyList(), tablet.exchange { it.export(read, "pc") }.changes, "nothing is sent back")
        assertEquals(emptyList(), assertIs<Merged.Whole>(tablet.pull(pc)).applied)
        val whole = pc.everything()
        assertEquals(emptyList(), assertIs<Merged.Whole>(tablet.exchange { it.merge(whole) }).applied)
    }

    @Test
    fun afterTheFirstTimeOnlyWhatChangedTravels() {
        settle(pc, tablet)
        pc.sql("UPDATE item SET status = 'discarded' WHERE id = 1")
        val head = pc.exchange { it.head() }
        val since = tablet.exchange { it.cursor(head.logId) }?.received
        val batch = pc.exchange { it.export(since, "tablet") }
        assertEquals(listOf("item"), batch.changes.map { it.entity })
    }

    @Test
    fun threeDevicesPassChangesAlong() {
        val phone = Replica(root, "phone", base.database)
        pc.study("Algebra")
        tablet.pull(pc)
        phone.pull(tablet)
        assertEquals(pc.texts(LINKS), phone.texts(LINKS))
        phone.sql("UPDATE material SET title = 'Algebra II' WHERE title = 'Algebra'")
        tablet.pull(phone)
        pc.pull(tablet)
        assertEquals("1", pc.text("SELECT count(*) FROM material WHERE title = 'Algebra II'"))
        settle(pc, tablet, phone)
        assertSame(pc, tablet, phone)
    }

    @Test
    fun anExchangeThatCannotBeAppliedWholeAppliesNothing() {
        pc.study("Algebra")
        val before = tablet.content()
        val head = pc.exchange { it.head() }
        val whole = pc.everything()
        val broken = whole.copy(changes = whole.changes.filterNot { it.entity == "chunk" })

        assertIs<Merged.Waiting>(tablet.exchange { it.merge(broken) })
        assertEquals(before, tablet.content())
        assertNull(tablet.exchange { it.resume(head) })
    }

    @Test
    fun anExchangeCutByAFailureAppliesNothing() {
        pc.study("Algebra")
        val before = tablet.content()
        val whole = pc.everything()
        val last = whole.changes.last()
        val broken = whole.copy(
            changes =
            whole.changes +
                last.copy(
                    uid = "other",
                    values = last.values.let {
                        kotlinx.serialization.json.JsonObject(emptyMap())
                    },
                ),
        )

        assertFails { tablet.exchange { it.merge(broken) } }
        assertEquals(before, tablet.content())
    }

    @Test
    fun copiesThatDivergedBeforeNotingChangesEndEqualWithoutLosingRows() {
        val files = listOf("one", "two").map { name ->
            Replica(root, name, base.database).also {
                it.sql("DELETE FROM change", "UPDATE material SET title = '$name'", "DELETE FROM change")
            }
        }
        settle(files[0], files[1])
        assertSame(files[0], files[1])
        assertEquals("two", files[0].text("SELECT title FROM material"))
        assertEquals("1", files[0].text("SELECT count(*) FROM sync_discarded"))
    }

    @Test
    fun aDatabaseCopiedToAnotherWriterIsAnotherLog() {
        settle(pc, tablet)
        val original = pc.exchange { it.head() }
        val copy = Replica(root, "copy", File(pc.database.path))
        val head = copy.exchange { it.head() }
        assertNotEquals(original.logId, head.logId)
        assertNull(copy.exchange { it.cursor(tablet.exchange { t -> t.head() }.logId) })
    }
}
