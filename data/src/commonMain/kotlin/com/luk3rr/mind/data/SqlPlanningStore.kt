/*
 * Filename: SqlPlanningStore.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.planning.LaneRow
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.PlanRows
import com.luk3rr.mind.core.planning.SubjectRow
import com.luk3rr.mind.core.planning.TaskRow
import com.luk3rr.mind.core.store.PlanningStore
import com.luk3rr.mind.core.store.PlanningWriter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val QUEUE_ROW = "queue"

/** What `planning.db` holds. */
internal fun SqlDriver.planRows(): PlanRows {
    val current = rows("SELECT current_uid FROM queue WHERE uid = ?", listOf(QUEUE_ROW)) { Columns(it).text() }
    return PlanRows(subjectRows(), current.firstOrNull(), laneRows(), taskRows())
}

private fun SqlDriver.subjectRows(): List<SubjectRow> = rows(
    "SELECT uid, title, rank, workspace_uid, seen_at, completed_at, deleted_at FROM subject ORDER BY rank, uid",
) {
    with(Columns(it)) {
        SubjectRow(
            uid = checkNotNull(text()),
            title = checkNotNull(text()),
            rank = checkNotNull(text()),
            workspaceUid = text(),
            seenAt = text(),
            completedAt = text(),
            deleted = text() != null,
        )
    }
}

private fun SqlDriver.laneRows(): List<LaneRow> =
    rows("SELECT uid, subject_uid, title, state, rank, deleted_at FROM lane ORDER BY rank, uid") {
        with(Columns(it)) {
            LaneRow(
                uid = checkNotNull(text()),
                subjectUid = checkNotNull(text()),
                title = checkNotNull(text()),
                state = LaneState.valueOf(checkNotNull(text()).uppercase()),
                rank = checkNotNull(text()),
                deleted = text() != null,
            )
        }
    }

private fun SqlDriver.taskRows(): List<TaskRow> =
    rows("SELECT uid, subject_uid, lane_uid, title, rank, deleted_at FROM task ORDER BY rank, uid") {
        with(Columns(it)) {
            TaskRow(
                uid = checkNotNull(text()),
                subjectUid = checkNotNull(text()),
                laneUid = checkNotNull(text()),
                title = checkNotNull(text()),
                rank = checkNotNull(text()),
                deleted = text() != null,
            )
        }
    }

/**
 * `planning.db` over one connection. Rows are only inserted and updated: the database refuses to remove them, and its
 * triggers note every change.
 */
internal class SqlPlanningStore(private val driver: SqlDriver) : PlanningStore {
    private val lock = Mutex()
    private val transacter = object : TransacterImpl(driver) {}

    override suspend fun appliedMigrations(): List<String> = driver.appliedMigrationIds()

    override suspend fun rows(): PlanRows = lock.withLock { driver.planRows() }

    override suspend fun <T> write(nowMs: Long, block: PlanningWriter.() -> T): T = lock.withLock {
        transacter.transactionWithResult {
            driver.run("UPDATE writer SET now_ms = ?", listOf(nowMs))
            SqlPlanningWriter(driver).block()
        }
    }

    override fun close() = driver.close()
}

@Suppress("TooManyFunctions") // one small function per write of the port
private class SqlPlanningWriter(private val driver: SqlDriver) : PlanningWriter {
    override fun rows() = driver.planRows()

    override fun insertSubject(uid: String, title: String, rank: String, createdAt: String) {
        driver.run(
            "INSERT INTO subject (uid, title, rank, created_at) VALUES (?, ?, ?, ?)",
            listOf(uid, title, rank, createdAt),
        )
    }

    override fun insertLane(lane: LaneRow, createdAt: String) {
        driver.run(
            "INSERT INTO lane (uid, subject_uid, title, state, rank, created_at) VALUES (?, ?, ?, ?, ?, ?)",
            listOf(lane.uid, lane.subjectUid, lane.title, lane.state.name.lowercase(), lane.rank, createdAt),
        )
    }

    override fun renameLane(laneUid: String, title: String) = saveColumn("lane", laneUid, "title", title)

    override fun saveLaneState(laneUid: String, state: LaneState) =
        saveColumn("lane", laneUid, "state", state.name.lowercase())

    override fun saveLaneRank(laneUid: String, rank: String) = saveColumn("lane", laneUid, "rank", rank)

    override fun deleteLane(laneUid: String, deletedAt: String) = saveColumn("lane", laneUid, "deleted_at", deletedAt)

    override fun insertTask(task: TaskRow, createdAt: String) {
        driver.run(
            "INSERT INTO task (uid, subject_uid, lane_uid, title, rank, created_at) VALUES (?, ?, ?, ?, ?, ?)",
            listOf(task.uid, task.subjectUid, task.laneUid, task.title, task.rank, createdAt),
        )
    }

    override fun renameTask(taskUid: String, title: String) = saveColumn("task", taskUid, "title", title)

    override fun saveTaskPlace(taskUid: String, subjectUid: String, laneUid: String, rank: String) {
        driver.run(
            "UPDATE task SET subject_uid = ?, lane_uid = ?, rank = ? WHERE uid = ?",
            listOf(subjectUid, laneUid, rank, taskUid),
        )
    }

    override fun deleteTask(taskUid: String, deletedAt: String) = saveColumn("task", taskUid, "deleted_at", deletedAt)

    override fun saveSeen(subjectUid: String, seenAt: String?) = saveSubject(subjectUid, "seen_at", seenAt)

    override fun saveCurrent(subjectUid: String) {
        driver.run("UPDATE queue SET current_uid = ? WHERE uid = ?", listOf(subjectUid, QUEUE_ROW))
    }

    override fun renameSubject(subjectUid: String, title: String) = saveSubject(subjectUid, "title", title)

    override fun saveRank(subjectUid: String, rank: String) = saveSubject(subjectUid, "rank", rank)

    override fun saveCompleted(subjectUid: String, completedAt: String?) =
        saveSubject(subjectUid, "completed_at", completedAt)

    override fun saveWorkspace(subjectUid: String, workspaceUid: String?) =
        saveSubject(subjectUid, "workspace_uid", workspaceUid)

    override fun deleteSubject(subjectUid: String, deletedAt: String) = saveSubject(subjectUid, "deleted_at", deletedAt)

    private fun saveSubject(uid: String, column: String, value: String?) = saveColumn("subject", uid, column, value)

    private fun saveColumn(table: String, uid: String, column: String, value: String?) {
        driver.run("UPDATE $table SET $column = ? WHERE uid = ?", listOf(value, uid))
    }
}
