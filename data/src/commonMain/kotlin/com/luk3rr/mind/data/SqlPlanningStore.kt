/*
 * Filename: SqlPlanningStore.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.planning.NewLane
import com.luk3rr.mind.core.planning.PlanRows
import com.luk3rr.mind.core.planning.SubjectRow
import com.luk3rr.mind.core.store.PlanningStore
import com.luk3rr.mind.core.store.PlanningWriter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val QUEUE_ROW = "queue"

/** What `planning.db` holds. */
internal fun SqlDriver.planRows(): PlanRows {
    val subjects = rows(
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
    val current = rows("SELECT current_uid FROM queue WHERE uid = ?", listOf(QUEUE_ROW)) { Columns(it).text() }
    return PlanRows(subjects, current.firstOrNull())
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

private class SqlPlanningWriter(private val driver: SqlDriver) : PlanningWriter {
    override fun rows() = driver.planRows()

    override fun insertSubject(uid: String, title: String, rank: String, createdAt: String) {
        driver.run(
            "INSERT INTO subject (uid, title, rank, created_at) VALUES (?, ?, ?, ?)",
            listOf(uid, title, rank, createdAt),
        )
    }

    override fun insertLane(lane: NewLane, createdAt: String) {
        driver.run(
            "INSERT INTO lane (uid, subject_uid, title, state, rank, created_at) VALUES (?, ?, ?, ?, ?, ?)",
            listOf(lane.uid, lane.subjectUid, lane.title, lane.state.name.lowercase(), lane.rank, createdAt),
        )
    }

    override fun saveSeen(subjectUid: String, seenAt: String?) {
        driver.run("UPDATE subject SET seen_at = ? WHERE uid = ?", listOf(seenAt, subjectUid))
    }

    override fun saveCurrent(subjectUid: String) {
        driver.run("UPDATE queue SET current_uid = ? WHERE uid = ?", listOf(subjectUid, QUEUE_ROW))
    }
}
