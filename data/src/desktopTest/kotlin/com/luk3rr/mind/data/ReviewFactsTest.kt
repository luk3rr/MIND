/*
 * Filename: ReviewFactsTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudyUndoOutput
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private const val COUNTS = "SELECT id, approved, approved_unedited, discarded_review FROM"

private fun run(kind: String, approved: Int, unedited: Int, discarded: Int) =
    "INSERT INTO generation_run (kind, subtype, model, requested, approved, approved_unedited, discarded_review, " +
        "created_at) VALUES ('$kind', 'basic', 'fake', 5, $approved, $unedited, $discarded, '$STAMP')"

private fun item(run: Int, status: String, edited: Int, approvedAt: Boolean) =
    "INSERT INTO item (run_id, kind, subtype, payload_json, status, edited, created_at, approved_at) VALUES " +
        "($run, 'card', 'basic', '{}', '$status', $edited, '$STAMP', ${if (approvedAt) "'$STAMP'" else "NULL"})"

private val REVIEWED = listOf(
    // A reviewed generation: three approved, two of them counted as unedited, and one thrown out of the drafts.
    run("card", 3, 2, 1),
    item(1, "approved", 0, true),
    item(1, "approved", 1, true),
    item(1, "discarded", 1, true),
    item(1, "discarded", 0, false),
    item(1, "draft", 0, false),
    // Written by hand: approved without a review, so nothing was counted.
    run("manual", 0, 0, 0),
    item(2, "approved", 0, true),
    // Counters no item can account for stay where they are.
    run("card", 4, 3, 2),
    item(3, "approved", 1, true),
)

/** The reviews of one card, the schedule it has now and the earlier ones each review remembers. */
private fun schedule(due: String) = """{"fsrsJson":"{}","due":"$due","state":1,"reps":1,"lapses":0}"""

/** A review as it is in the database; without a [device] it is one made before reviews said where. */
private fun review(at: String, previousDue: String?, device: String?) =
    "INSERT INTO review_log (item_id, rating, reviewed_at, previous_state_json, day) VALUES " +
        "(1, 3, '$at', ${previousDue?.let { "'${schedule(it)}'" } ?: "NULL"}, '2026-03-01');" +
        "UPDATE review_log SET device = ${device?.let { "'$it'" } ?: "NULL"} WHERE reviewed_at = '$at'"

/** What the review decided is kept on the items, and undo takes back what was done here last. */
class ReviewFactsTest {
    private val root = Files.createTempDirectory("mind-facts").toFile()

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun frozen(): File {
        val database = File(root, "a/workspace.db")
        database.parentFile.mkdirs()
        migrateFile(database, frozenMigrations)
        database.runSql(*REVIEWED.toTypedArray())
        return database
    }

    @Test
    fun theCountsOfTheGenerationsAreTheSameAfterTheConversion() {
        val database = frozen()
        val before = database.sqlTexts("$COUNTS generation_run ORDER BY id")
        migrateFile(database)
        assertEquals(before, database.sqlTexts("$COUNTS live_generation_run ORDER BY id"))
        assertEquals(
            listOf("1|unedited|0", "2|unedited|0", "3|edited|0", "4|∅|1", "5|∅|0", "6|∅|0", "7|unedited|0"),
            database.sqlTexts("SELECT id, review_approval, review_discarded FROM item ORDER BY id"),
        )
        assertEquals(
            listOf("1|0|0|0", "2|0|0|0", "3|3|2|2"),
            database.sqlTexts("$COUNTS generation_run ORDER BY id"),
        )
        assertEquals(emptyList(), database.changes())
    }

    @Test
    fun aDecisionOfTheReviewChangesTheItemAndTheCountsFollow() = runBlocking {
        val database = frozen()
        migrateFile(database)
        val store = SqlWritableWorkspaceStore(writableDriver(database.path), writer = ChangeWriter("a") { FORMAT_NOW })
        store.write {
            recordApproval(5, edited = false)
            recordReviewDiscard(4, discarded = false)
        }
        store.close()
        assertEquals(listOf("1|4|3|0"), database.sqlTexts("$COUNTS live_generation_run WHERE id = 1"))
        // Two items changed, and no run: counts do not travel.
        assertEquals(listOf("item", "item"), database.changes().map { it.substringBefore('|') })
    }

    /** A data folder of the app with one workspace holding a card, and the reviews given to it. */
    private suspend fun studied(vararg reviews: String, scheduled: Boolean = true): Triple<CoreApi, Int, File> {
        val dir = File(root, "data")
        val core = MindCore.open(dir.absolutePath, { FORMAT_NOW }, { 0 })
        assertIs<Result.Ok<*>>(core.dataFolder.start())
        val id = (core.workspaces.create(WorkspaceCreateInput("Botany")) as Result.Ok).data.id
        val database = File(File(dir, "workspaces").listFiles().orEmpty().single(), "workspace.db")
        assertIs<Result.Ok<*>>(core.openWorkspace(id))
        database.runSql(
            run("card", 0, 0, 0),
            item(1, "approved", 0, true),
            *reviews.flatMap { it.split(';') }.toTypedArray(),
        )
        if (scheduled) {
            database.runSql(
                "INSERT INTO card_state (item_id, fsrs_json, due, updated_at) VALUES (1, '{}', 'now', '$STAMP')",
            )
        }
        return Triple(core, id, database)
    }

    private fun File.history() = sqlTexts("SELECT reviewed_at FROM live_review_log ORDER BY reviewed_at")

    private fun File.due() = sqlTexts("SELECT due FROM live_card_state").singleOrNull()

    private suspend fun CoreApi.undone(workspaceId: Int): Int? = assertIs<Result.Ok<StudyUndoOutput>>(
        study.undo(WorkspaceOnlyInput(workspaceId)),
    ).data.itemId

    @Test
    fun undoTakesTheLatestReviewByTimeAndNotByNumber() = runBlocking {
        val (core, id, database) = studied(
            review("2026-03-02T10:00:00.000Z", "second", null),
            review("2026-03-01T10:00:00.000Z", null, null),
        )
        assertEquals(1, core.undone(id))
        assertEquals(listOf("2026-03-01T10:00:00.000Z"), database.history())
        assertEquals("second", database.due())
        assertEquals(1, core.undone(id))
        assertEquals(emptyList(), database.history())
        assertNull(database.due())
        assertNull(core.undone(id))
        (core as AutoCloseable).close()
    }

    @Test
    fun undoLeavesTheReviewsOfOtherDevicesAndTheScheduleTheyGave() = runBlocking {
        val (core, id, database) = studied(
            review("2026-03-01T10:00:00.000Z", "mine", null),
            review("2026-03-03T10:00:00.000Z", "theirs", "another"),
        )
        assertEquals(1, core.undone(id))
        assertEquals(listOf("2026-03-03T10:00:00.000Z"), database.history())
        assertEquals("now", database.due())
        assertNull(core.undone(id))
        (core as AutoCloseable).close()
    }

    @Test
    fun aReviewMadeNowSaysWhereItWasMade() = runBlocking {
        val (core, id, database) = studied(scheduled = false)
        assertIs<Result.Ok<*>>(core.study.rate(StudyRateInput(id, 1, 3)))
        assertEquals(
            listOf(File(root, "data/$WRITER_ID_FILE").readText()),
            database.sqlTexts("SELECT device FROM review_log"),
        )
        (core as AutoCloseable).close()
    }
}
