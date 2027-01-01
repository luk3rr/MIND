/*
 * Filename: store/PlanningStore.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

import com.luk3rr.mind.core.planning.CardPlace
import com.luk3rr.mind.core.planning.LaneRow
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.MarkerRow
import com.luk3rr.mind.core.planning.PlanRows
import com.luk3rr.mind.core.planning.PlanningCopies
import com.luk3rr.mind.core.planning.TagRow
import com.luk3rr.mind.core.planning.TaskEvent
import com.luk3rr.mind.core.planning.TaskNotes
import com.luk3rr.mind.core.planning.TaskRow

/** The reads and writes a use case of the planning makes inside one transaction. */
@Suppress("TooManyFunctions") // one function per write
interface PlanningWriter {
    /** What the database holds, as this transaction sees it. */
    fun rows(): PlanRows

    /** Adds a subject at the position [rank]. */
    fun insertSubject(uid: String, title: String, rank: String, createdAt: String)

    fun insertLane(lane: LaneRow, createdAt: String)

    fun renameLane(laneUid: String, title: String)

    fun saveLaneState(laneUid: String, state: LaneState)

    fun saveLaneRank(laneUid: String, rank: String)

    fun deleteLane(laneUid: String, deletedAt: String)

    fun insertTask(task: TaskRow, createdAt: String)

    /** Sets the number of a task and the places it had before. */
    fun saveNumber(taskUid: String, number: Int?, former: List<CardPlace>)

    /** Sets what the identifiers of the cards of a subject start with; `null` for none. */
    fun savePrefix(subjectUid: String, prefix: String?)

    fun renameTask(taskUid: String, title: String)

    /** Puts a task in a lane of a subject, at the position [rank]. */
    fun saveTaskPlace(taskUid: String, subjectUid: String, laneUid: String, rank: String)

    fun deleteTask(taskUid: String, deletedAt: String)

    fun saveNotes(taskUid: String, notes: TaskNotes)

    fun insertMarker(marker: MarkerRow, createdAt: String)

    fun renameMarker(markerUid: String, title: String)

    fun saveMarkerRank(markerUid: String, rank: String)

    fun deleteMarker(markerUid: String, deletedAt: String)

    /** Checks or unchecks a marker on a task: always the same row for the same pair. */
    fun saveMark(taskUid: String, markerUid: String, checked: Boolean, at: String)

    /** Adds, renames or removes ([TagRow.deleted]) a tag of a task: always the same row for the same pair. */
    fun saveTag(tag: TagRow, at: String)

    /** Sets when the queue last moved on from a subject; `null` for never. */
    fun saveSeen(subjectUid: String, seenAt: String?)

    /** Points the queue to its current subject. */
    fun saveCurrent(subjectUid: String)

    fun renameSubject(subjectUid: String, title: String)

    fun saveRank(subjectUid: String, rank: String)

    /** Sets when a subject was concluded; `null` puts it back in the queue. */
    fun saveCompleted(subjectUid: String, completedAt: String?)

    /** Sets the identifier of the workspace a subject leads to; `null` for none. */
    fun saveWorkspace(subjectUid: String, workspaceUid: String?)

    /** Adds to the history of the cards. Nothing there is ever changed. */
    fun insertEvent(event: TaskEvent)

    /** Marks a subject as deleted; what belongs to it is no longer read. */
    fun deleteSubject(subjectUid: String, deletedAt: String)
}

/** The planning database, `planning.db`. */
interface PlanningStore : AutoCloseable {
    suspend fun appliedMigrations(): List<String>

    suspend fun rows(): PlanRows

    /** The history of every card, oldest first. */
    suspend fun events(): List<TaskEvent>

    /**
     * Runs [block] in one transaction taken up front; anything it throws rolls the whole transaction back. [nowMs] is
     * the time noted for the changes. A store opened read-only refuses.
     */
    suspend fun <T> write(nowMs: Long, block: PlanningWriter.() -> T): T
}

/** What the planning needs from the files of a data folder. */
interface PlanningFiles {
    /** Whether `<dataDir>/planning.db` exists. */
    suspend fun planningExists(dataDir: String): Boolean = false

    /** Creates `<dataDir>/planning.db` with every migration applied, recorded at [appliedAt]. */
    suspend fun createPlanning(dataDir: String, appliedAt: String): Unit = error("not available here")

    /** Opens `<dataDir>/planning.db`, which must exist. */
    suspend fun openPlanning(dataDir: String, writable: Boolean): PlanningStore = error("not available here")

    /** The backups of the planning of a data folder, or `null` for stores that keep no files. */
    fun planningCopies(dataDir: String): PlanningCopies? = null

    /** Applies the migrations a planning database of an older version lacks, in place. */
    suspend fun migratePlanning(dataDir: String, appliedAt: String): Unit = error("not available here")
}
