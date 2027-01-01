/*
 * Filename: SqlPlanningStore.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.planning.CardPlace
import com.luk3rr.mind.core.planning.LaneRow
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.MarkRow
import com.luk3rr.mind.core.planning.MarkerRow
import com.luk3rr.mind.core.planning.PlanRows
import com.luk3rr.mind.core.planning.SubjectRow
import com.luk3rr.mind.core.planning.TagRow
import com.luk3rr.mind.core.planning.TaskEvent
import com.luk3rr.mind.core.planning.TaskNotes
import com.luk3rr.mind.core.planning.TaskRow
import com.luk3rr.mind.core.store.PlanningStore
import com.luk3rr.mind.core.store.PlanningWriter
import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.ExchangingStore
import com.luk3rr.mind.data.exchange.PLANNING_RULES
import com.luk3rr.mind.data.exchange.RowExchange
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val QUEUE_ROW = "queue"

/** What `planning.db` holds. */
internal fun SqlDriver.planRows(): PlanRows {
    val current = rows("SELECT current_uid FROM queue WHERE uid = ?", listOf(QUEUE_ROW)) { Columns(it).text() }
    return PlanRows(subjectRows(), current.firstOrNull(), laneRows(), taskRows(), markerRows(), markRows(), tagRows())
}

private fun SqlDriver.markerRows(): List<MarkerRow> =
    rows("SELECT uid, title, rank, deleted_at FROM marker ORDER BY rank, uid") {
        with(Columns(it)) {
            MarkerRow(checkNotNull(text()), checkNotNull(text()), checkNotNull(text()), deleted = text() != null)
        }
    }

private fun SqlDriver.markRows(): List<MarkRow> = rows("SELECT task_uid, marker_uid, deleted_at FROM task_marker") {
    with(Columns(it)) { MarkRow(checkNotNull(text()), checkNotNull(text()), deleted = text() != null) }
}

private fun SqlDriver.tagRows(): List<TagRow> = rows("SELECT uid, task_uid, title, deleted_at FROM task_tag") {
    with(Columns(it)) {
        val uid = checkNotNull(text())
        val task = checkNotNull(text())
        TagRow(task, uid.removePrefix(pairUid(task, "")), checkNotNull(text()), deleted = text() != null)
    }
}

/** The identifier of a row that stands for a pair: two devices that pair the same two make the same row. */
private fun pairUid(first: String, second: String) = "$first:$second"

private fun SqlDriver.subjectRows(): List<SubjectRow> = rows(
    "SELECT uid, title, rank, workspace_uid, seen_at, completed_at, deleted_at, prefix, created_at " +
        "FROM subject ORDER BY rank, uid",
) {
    with(Columns(it)) {
        SubjectRow(
            uid = checkNotNull(text()),
            title = checkNotNull(text()),
            rank = checkNotNull(text()),
            workspaceUid = text(),
            seenAt = text(),
            completedAt = text(),
            deletedAt = text(),
            deleted = false,
            prefix = text(),
            createdAt = checkNotNull(text()),
        ).let { row -> row.copy(deleted = row.deletedAt != null) }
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

private fun SqlDriver.taskRows(): List<TaskRow> = rows(
    "SELECT uid, subject_uid, lane_uid, title, rank, deleted_at, description, due_date, parent_uid, number, " +
        "former_numbers, created_at FROM task ORDER BY rank, uid",
) {
    with(Columns(it)) {
        TaskRow(
            uid = checkNotNull(text()),
            subjectUid = checkNotNull(text()),
            laneUid = checkNotNull(text()),
            title = checkNotNull(text()),
            rank = checkNotNull(text()),
            deletedAt = text(),
            notes = TaskNotes(checkNotNull(text()), text(), text()),
            number = long()?.toInt(),
            former = cardPlaces(checkNotNull(text())),
            createdAt = checkNotNull(text()),
        ).let { row -> row.copy(deleted = row.deletedAt != null) }
    }
}

/** The former places of a task as they are stored: `subjectUid:number`, separated by spaces. */
private fun cardPlaces(stored: String): List<CardPlace> = stored.split(' ').mapNotNull { place ->
    val number = place.substringAfterLast(':').toIntOrNull()
    number?.let { CardPlace(place.substringBeforeLast(':'), it) }
}

/**
 * `planning.db` over one connection. Rows are only inserted and updated: the database refuses to remove them, and its
 * triggers note every change.
 */
internal class SqlPlanningStore(
    private val driver: SqlDriver,
    /** Who and when the changes of this connection are; without it nothing can be exchanged. */
    private val writer: ChangeWriter? = null,
    /** Keeps a copy of the database before an exchange replaces something, under a name made from the time given. */
    private val keepCopy: (String) -> Unit = {},
    /** Told after each write that was committed. */
    private val onWritten: () -> Unit = {},
) : PlanningStore,
    ExchangingStore {
    private val lock = Mutex()
    private val transacter = object : TransacterImpl(driver) {}

    override suspend fun appliedMigrations(): List<String> = driver.appliedMigrationIds()

    override suspend fun rows(): PlanRows = lock.withLock { driver.planRows() }

    override suspend fun events(): List<TaskEvent> = lock.withLock { driver.eventRows() }

    override suspend fun <T> write(nowMs: Long, block: PlanningWriter.() -> T): T = lock.withLock {
        transacter.transactionWithResult {
            driver.run("UPDATE writer SET now_ms = ?", listOf(nowMs))
            writer?.let { driver.run("UPDATE writer SET device = ?", listOf(it.device)) }
            SqlPlanningWriter(driver).block()
        }.also { onWritten() }
    }

    override suspend fun <T> exchanging(block: (ChangeLog) -> T): T = lock.withLock {
        val who = checkNotNull(writer) { "an exchange needs to know who writes" }
        block(RowExchange(driver, PLANNING_RULES, who, keepCopy))
    }

    override fun close() = driver.close()
}

@Suppress("TooManyFunctions") // one small function per write of the port
private class SqlPlanningWriter(private val driver: SqlDriver) : PlanningWriter {
    override fun rows() = driver.planRows()

    override fun insertEvent(event: TaskEvent) = driver.insertEvent(event)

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
        if (task.notes != TaskNotes()) saveNotes(task.uid, task.notes)
        if (task.number != null || task.former.isNotEmpty()) saveNumber(task.uid, task.number, task.former)
    }

    override fun saveNumber(taskUid: String, number: Int?, former: List<CardPlace>) {
        driver.run(
            "UPDATE task SET number = ?, former_numbers = ? WHERE uid = ?",
            listOf(number, former.joinToString(" ") { "${it.subjectUid}:${it.number}" }, taskUid),
        )
    }

    override fun savePrefix(subjectUid: String, prefix: String?) = saveSubject(subjectUid, "prefix", prefix)

    override fun saveNotes(taskUid: String, notes: TaskNotes) {
        driver.run(
            "UPDATE task SET description = ?, due_date = ?, parent_uid = ? WHERE uid = ?",
            listOf(notes.description, notes.dueDate, notes.parentUid, taskUid),
        )
    }

    override fun insertMarker(marker: MarkerRow, createdAt: String) {
        driver.run(
            "INSERT INTO marker (uid, title, rank, created_at) VALUES (?, ?, ?, ?)",
            listOf(marker.uid, marker.title, marker.rank, createdAt),
        )
    }

    override fun renameMarker(markerUid: String, title: String) = saveColumn("marker", markerUid, "title", title)

    override fun saveMarkerRank(markerUid: String, rank: String) = saveColumn("marker", markerUid, "rank", rank)

    override fun deleteMarker(markerUid: String, deletedAt: String) =
        saveColumn("marker", markerUid, "deleted_at", deletedAt)

    override fun saveMark(taskUid: String, markerUid: String, checked: Boolean, at: String) {
        driver.run(
            "INSERT INTO task_marker (uid, task_uid, marker_uid, created_at, deleted_at) VALUES (?, ?, ?, ?, ?) " +
                "ON CONFLICT (uid) DO UPDATE SET deleted_at = excluded.deleted_at",
            listOf(pairUid(taskUid, markerUid), taskUid, markerUid, at, at.takeUnless { checked }),
        )
    }

    override fun saveTag(tag: TagRow, at: String) {
        driver.run(
            "INSERT INTO task_tag (uid, task_uid, title, created_at, deleted_at) VALUES (?, ?, ?, ?, ?) " +
                "ON CONFLICT (uid) DO UPDATE SET title = excluded.title, deleted_at = excluded.deleted_at",
            listOf(pairUid(tag.taskUid, tag.key), tag.taskUid, tag.title, at, at.takeIf { tag.deleted }),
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
