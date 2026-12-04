/*
 * Filename: planning/MemoryPlanning.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.store.PlanningStore
import com.luk3rr.mind.core.store.PlanningWriter
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.study.MemoryWorkspace

internal const val PLANNING_MIGRATION = "p0"

/** A data folder whose planning database is kept in memory; a write that fails leaves it as it was. */
internal class MemoryPlanning(val memory: Memory = Memory(MemoryWorkspace())) : StoreFactory by memory {
    var rows: PlanRows? = null
    val lanes = mutableListOf<NewLane>()
    var applied = listOf(PLANNING_MIGRATION)
    var failWrites = false
    var migrated = 0
    var lock: String? = null
    private var opened = 0

    val openStores: Int get() = opened

    override suspend fun writerLockText(dataDir: String) = lock

    override fun processAlive(pid: Int) = true

    override suspend fun planningExists(dataDir: String) = rows != null

    override suspend fun createPlanning(dataDir: String, appliedAt: String) {
        rows = PlanRows()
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

        override suspend fun <T> write(nowMs: Long, block: PlanningWriter.() -> T): T {
            check(writable) { "read only" }
            val saved = this@MemoryPlanning.rows
            val savedLanes = lanes.toList()
            return try {
                Writer().block().also { check(!failWrites) { "the disk is full" } }
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                this@MemoryPlanning.rows = saved
                lanes.clear()
                lanes += savedLanes
                throw error
            }
        }

        override fun close() {
            opened -= 1
        }
    }

    private inner class Writer : PlanningWriter {
        override fun rows() = checkNotNull(this@MemoryPlanning.rows)

        override fun insertSubject(uid: String, title: String, rank: String, createdAt: String) {
            change { copy(subjects = subjects + SubjectRow(uid, title, rank, null, null, null, false)) }
        }

        override fun insertLane(lane: NewLane, createdAt: String) {
            lanes += lane
        }

        override fun saveSeen(subjectUid: String, seenAt: String?) = edit(subjectUid) { copy(seenAt = seenAt) }

        override fun saveCurrent(subjectUid: String) = change { copy(currentUid = subjectUid) }

        private fun edit(uid: String, block: SubjectRow.() -> SubjectRow) =
            change { copy(subjects = subjects.map { if (it.uid == uid) it.block() else it }) }

        private fun change(block: PlanRows.() -> PlanRows) {
            this@MemoryPlanning.rows = rows().block()
        }
    }
}
