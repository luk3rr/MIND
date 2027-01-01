/*
 * Filename: TaskHistoryStoreTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.ChangeOrigin
import com.luk3rr.mind.core.planning.EditedField
import com.luk3rr.mind.core.planning.LaneSpot
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.TaskEvent
import com.luk3rr.mind.core.planning.TaskEventKind
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private const val AT = "2027-01-01T10:00:00.000Z"

class TaskHistoryStoreTest {
    private val dir = scratchFolder("mind-history")

    @AfterTest
    fun remove() {
        dir.deleteRecursively()
    }

    @Test
    fun aPlanningOfBeforeTheHistoryGainsItEmptyAndKeepsWhatItWrites() = runBlocking {
        val factory = BundledStoreFactory { 0 }
        val older = GeneratedMigrations.planning.takeWhile { it.id != "0004_task_history.sql" }
        // An empty database to bring up to that older version.
        planningDb(dir) {}
        migrateDatabase(dir.resolve("planning.db").path, older, AT)
        factory.migratePlanning(dir.path, AT)

        val event = TaskEvent(
            uid = "e1",
            taskUid = "t1",
            at = AT,
            kind = TaskEventKind.MOVED,
            origin = ChangeOrigin.MCP,
            client = "claude-code",
            from = LaneSpot("s", "l1", "A fazer", LaneState.TODO),
            to = LaneSpot("s", "l2", "Feito", LaneState.DONE),
            fields = setOf(EditedField.TITLE, EditedField.DUE),
        )
        val bare = TaskEvent("e2", "t1", AT, TaskEventKind.EDITED)
        factory.openPlanning(dir.path, writable = true).use { store ->
            assertEquals(emptyList(), store.events())
            store.write(1) {
                insertEvent(event)
                insertEvent(bare)
            }
            assertEquals(listOf(event, bare), store.events())
        }
    }

    @Test
    fun theAppRecordsWhatIsDoneToACard() = runBlocking {
        val core = MindCore.open(dir.absolutePath, { 1_000 }, { 0 })
        try {
            core.dataFolder.start()
            val plan = assertIs<Result.Ok<com.luk3rr.mind.core.planning.PlanView>>(
                core.planning.createSubject("Álgebra"),
            ).data
            val subject = plan.queue[0]
            core.planning.createTask(
                com.luk3rr.mind.core.planning.TaskDraft(subject.uid, subject.lanes[0].uid, "Ler"),
            )
        } finally {
            (core as AutoCloseable).close()
        }
        planningDb(dir) {
            assertEquals(
                listOf(listOf("created", "manual", "A fazer")),
                it.texts("SELECT kind, origin, to_lane FROM task_event"),
            )
        }
    }
}
