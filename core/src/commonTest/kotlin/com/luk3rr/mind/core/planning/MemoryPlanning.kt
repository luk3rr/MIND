/*
 * Filename: planning/MemoryPlanning.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.AppWriter
import com.luk3rr.mind.core.store.PlanningStore
import com.luk3rr.mind.core.store.PlanningWriter
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.study.MemoryWorkspace

internal const val PLANNING_MIGRATION = "p0"

/** A data folder whose planning database is kept in memory; a write that fails leaves it as it was. */
internal class MemoryPlanning(val memory: Memory = Memory(MemoryWorkspace())) : StoreFactory by memory {
    var rows: PlanRows? = null
    var events: List<TaskEvent> = emptyList()
    val lanes: List<LaneRow> get() = rows?.lanes.orEmpty()
    var applied = listOf(PLANNING_MIGRATION)
    var failWrites = false
    var migrated = 0
    var lock: String? = null

    /** The settings of `app.db` on this device. */
    val deviceSettings = mutableMapOf<String, String>()
    var failSettings = false

    private val app = object : AppWritableStore by memory.app.store {
        override suspend fun settingValues(): Map<String, String> = deviceSettings.toMap()

        override suspend fun <T> write(block: AppWriter.() -> T): T = memory.app.store.write {
            val writer = this
            object : AppWriter by writer {
                override fun saveSetting(key: String, value: String) {
                    check(!failSettings) { "the registry is locked" }
                    deviceSettings[key] = value
                }
            }.block()
        }
    }

    override suspend fun openApp(dataDir: String): AppStore = app

    override suspend fun openWritableApp(dataDir: String): AppWritableStore = app
    private var opened = 0

    val openStores: Int get() = opened

    override suspend fun writerLockText(dataDir: String) = lock

    override fun processAlive(pid: Int) = true

    override suspend fun planningExists(dataDir: String) = rows != null

    override suspend fun createPlanning(dataDir: String, appliedAt: String) {
        rows = PlanRows(
            markers = listOf(MarkerRow("marker-theory", "Teoria", "h"), MarkerRow("marker-questions", "Questões", "p")),
        )
    }

    override suspend fun migratePlanning(dataDir: String, appliedAt: String) {
        migrated += 1
        applied = listOf(PLANNING_MIGRATION)
    }

    override suspend fun openPlanning(dataDir: String, writable: Boolean): PlanningStore {
        opened += 1
        return Store(writable)
    }

    private inner class Store(private val writable: Boolean) : PlanningStore {
        override suspend fun appliedMigrations() = applied

        override suspend fun rows() = checkNotNull(this@MemoryPlanning.rows)

        override suspend fun events() = this@MemoryPlanning.events

        override suspend fun <T> write(nowMs: Long, block: PlanningWriter.() -> T): T {
            check(writable) { "read only" }
            val saved = this@MemoryPlanning.rows
            val history = this@MemoryPlanning.events
            return try {
                Writer().block().also { check(!failWrites) { "the disk is full" } }
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                this@MemoryPlanning.rows = saved
                this@MemoryPlanning.events = history
                throw error
            }
        }

        override fun close() {
            opened -= 1
        }
    }

    @Suppress("TooManyFunctions") // one function per write of the port
    private inner class Writer : PlanningWriter {
        override fun rows() = checkNotNull(this@MemoryPlanning.rows)

        override fun insertEvent(event: TaskEvent) {
            this@MemoryPlanning.events = this@MemoryPlanning.events + event
        }

        override fun insertSubject(uid: String, title: String, rank: String, createdAt: String) {
            change {
                copy(subjects = subjects + SubjectRow(uid, title, rank, null, null, null, false, createdAt = createdAt))
            }
        }

        override fun insertLane(lane: LaneRow, createdAt: String) = change { copy(lanes = lanes + lane) }

        override fun renameLane(laneUid: String, title: String) = lane(laneUid) { copy(title = title) }

        override fun saveLaneState(laneUid: String, state: LaneState) = lane(laneUid) { copy(state = state) }

        override fun saveLaneRank(laneUid: String, rank: String) = lane(laneUid) { copy(rank = rank) }

        override fun deleteLane(laneUid: String, deletedAt: String) = lane(laneUid) { copy(deleted = true) }

        override fun insertTask(task: TaskRow, createdAt: String) =
            change { copy(tasks = tasks + task.copy(createdAt = createdAt)) }

        override fun saveNumber(taskUid: String, number: Int?, former: List<CardPlace>) =
            task(taskUid) { copy(number = number, former = former) }

        override fun savePrefix(subjectUid: String, prefix: String?) = edit(subjectUid) { copy(prefix = prefix) }

        override fun renameTask(taskUid: String, title: String) = task(taskUid) { copy(title = title) }

        override fun saveTaskPlace(taskUid: String, subjectUid: String, laneUid: String, rank: String) =
            task(taskUid) { copy(subjectUid = subjectUid, laneUid = laneUid, rank = rank) }

        override fun deleteTask(taskUid: String, deletedAt: String) = task(taskUid) {
            copy(deleted = true, deletedAt = deletedAt)
        }

        override fun saveNotes(taskUid: String, notes: TaskNotes) = task(taskUid) { copy(notes = notes) }

        override fun insertMarker(marker: MarkerRow, createdAt: String) = change { copy(markers = markers + marker) }

        override fun renameMarker(markerUid: String, title: String) = marker(markerUid) { copy(title = title) }

        override fun saveMarkerRank(markerUid: String, rank: String) = marker(markerUid) { copy(rank = rank) }

        override fun deleteMarker(markerUid: String, deletedAt: String) = marker(markerUid) { copy(deleted = true) }

        override fun saveMark(taskUid: String, markerUid: String, checked: Boolean, at: String) = change {
            val others = marks.filterNot { it.taskUid == taskUid && it.markerUid == markerUid }
            copy(marks = others + MarkRow(taskUid, markerUid, !checked))
        }

        override fun saveTag(tag: TagRow, at: String) = change {
            copy(tags = tags.filterNot { it.taskUid == tag.taskUid && it.key == tag.key } + tag)
        }

        private fun marker(uid: String, block: MarkerRow.() -> MarkerRow) =
            change { copy(markers = markers.map { if (it.uid == uid) it.block() else it }) }

        private fun lane(uid: String, block: LaneRow.() -> LaneRow) =
            change { copy(lanes = lanes.map { if (it.uid == uid) it.block() else it }) }

        private fun task(uid: String, block: TaskRow.() -> TaskRow) =
            change { copy(tasks = tasks.map { if (it.uid == uid) it.block() else it }) }

        override fun saveSeen(subjectUid: String, seenAt: String?) = edit(subjectUid) { copy(seenAt = seenAt) }

        override fun saveCurrent(subjectUid: String) = change { copy(currentUid = subjectUid) }

        override fun renameSubject(subjectUid: String, title: String) = edit(subjectUid) { copy(title = title) }

        override fun saveRank(subjectUid: String, rank: String) = edit(subjectUid) { copy(rank = rank) }

        override fun saveCompleted(subjectUid: String, completedAt: String?) =
            edit(subjectUid) { copy(completedAt = completedAt) }

        override fun saveWorkspace(subjectUid: String, workspaceUid: String?) =
            edit(subjectUid) { copy(workspaceUid = workspaceUid) }

        override fun deleteSubject(subjectUid: String, deletedAt: String) = edit(subjectUid) {
            copy(deleted = true, deletedAt = deletedAt)
        }

        private fun edit(uid: String, block: SubjectRow.() -> SubjectRow) =
            change { copy(subjects = subjects.map { if (it.uid == uid) it.block() else it }) }

        private fun change(block: PlanRows.() -> PlanRows) {
            this@MemoryPlanning.rows = rows().block()
        }
    }
}
