/*
 * Filename: planning/PlanningService.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.PlanningWriter

private const val NOT_DELETED = "Este assunto não está arquivado."
private const val NOT_QUEUED = "Este assunto não está mais na fila."
private const val REPEATED_SUBJECT = "Informe cada assunto uma só vez."
private const val EMPTY_QUEUE = "A fila não tem assuntos."
private const val BAD_PREFIX = "Use de 2 a 10 letras sem acento ou números, começando por uma letra."

/** The lanes a subject starts with. */
private val STARTING_LANES =
    listOf("A fazer" to LaneState.TODO, "Fazendo" to LaneState.DOING, "Feito" to LaneState.DONE)

/** The use cases of the queue of subjects. */
@Suppress("TooManyFunctions") // one function per thing the person can do with the queue
internal class PlanningService(private val session: PlanningSession, private val ids: IdSource) {
    suspend fun load(): Result<PlanView> = session.load()

    /** Adds a subject at the end of the queue, with its starting lanes; the first one becomes the current. */
    suspend fun createSubject(rawTitle: String): Result<PlanView> = session.titled(rawTitle, "ao assunto") { title ->
        session.changing { now ->
            val rows = rows()
            val uid = ids.newId()
            insertSubject(uid, title, QueueRules.lastRank(rows), now)
            var rank: String? = null
            for ((name, state) in STARTING_LANES) {
                rank = Ranks.between(rank, null)
                insertLane(LaneRow(ids.newId(), uid, name, state, rank), now)
            }
            if (QueueRules.current(rows) == null) saveCurrent(uid)
        }
    }

    suspend fun renameSubject(subjectUid: String, rawTitle: String): Result<PlanView> =
        session.titled(rawTitle, "ao assunto") { title ->
            session.changing {
                requireSubject(subjectUid)
                renameSubject(subjectUid, title)
            }
        }

    /**
     * Sets what the identifiers of the cards of a subject start with, which numbers the cards that have none; a blank
     * one takes the identifiers away, keeping the numbers.
     */
    suspend fun setPrefix(subjectUid: String, raw: String): Result<PlanView> {
        val prefix = CardIds.prefix(raw)
        if (raw.isNotBlank() && prefix == null) return invalidPrefix(BAD_PREFIX)
        return session.changing {
            requireSubject(subjectUid)
            val other = rows().subjects.firstOrNull {
                !it.deleted && it.uid != subjectUid && prefix != null && it.prefix == prefix
            }
            if (other != null) refuse(ErrorCode.VALIDATION_ERROR, "$prefix já é o prefixo de “${other.title}”.")
            savePrefix(subjectUid, prefix)
        }
    }

    private fun invalidPrefix(message: String) =
        fail(ErrorCode.VALIDATION_ERROR, message, listOf(FieldError("prefix", message)))

    /** Moves a subject one place up or down the queue; the current one stays the current. */
    suspend fun moveSubject(subjectUid: String, up: Boolean): Result<PlanView> = session.changing {
        requireQueued(subjectUid)
        val rows = rows()
        // The pointer is written down before the order changes, so it does not depend on the old places.
        QueueRules.current(rows)?.let { if (it.uid != rows.currentUid) saveCurrent(it.uid) }
        QueueRules.moved(rows, subjectUid, up).forEach { (uid, rank) -> saveRank(uid, rank) }
    }

    /**
     * Gives subjects of the queue the order of [subjectUids]: they take, in that order, the places the same subjects
     * had, and the others stay where they are. The current one stays the current.
     */
    suspend fun reorderSubjects(subjectUids: List<String>): Result<PlanView> = session.changing {
        if (subjectUids.isEmpty() || subjectUids.toSet().size != subjectUids.size) {
            refuse(ErrorCode.VALIDATION_ERROR, REPEATED_SUBJECT)
        }
        subjectUids.forEach { requireQueued(it) }
        val rows = rows()
        QueueRules.current(rows)?.let { if (it.uid != rows.currentUid) saveCurrent(it.uid) }
        val queue = QueueRules.queue(rows)
        val places = queue.filter { it.uid in subjectUids }.map { it.rank }
        val ranks = queue.associate { it.uid to it.rank }
        subjectUids.forEachIndexed { at, uid -> if (ranks[uid] != places[at]) saveRank(uid, places[at]) }
    }

    /** Takes a subject out of the queue, keeping what it has; when it was the current, the next one becomes it. */
    suspend fun completeSubject(subjectUid: String): Result<PlanView> = session.changing { now ->
        requireQueued(subjectUid)
        moveOn(subjectUid)
        saveCompleted(subjectUid, now)
    }

    /** Puts a concluded subject back in its place of the queue. */
    suspend fun returnSubject(subjectUid: String): Result<PlanView> = session.changing {
        requireSubject(subjectUid)
        val empty = QueueRules.current(rows()) == null
        saveCompleted(subjectUid, null)
        if (empty) saveCurrent(subjectUid)
    }

    suspend fun deleteSubject(subjectUid: String): Result<PlanView> = session.changing { now ->
        requireSubject(subjectUid)
        moveOn(subjectUid)
        deleteSubject(subjectUid, now)
    }

    /** Brings back a deleted subject as a copy at the end of the queue, with its lanes, tasks, markers and tags. */
    suspend fun restoreSubject(subjectUid: String): Result<Restored> {
        val uid = ids.newId()
        val restored = mutableMapOf<String, String>()
        return session.changing({ restored }) { now ->
            val rows = rows()
            val old = rows.subjects.firstOrNull { it.uid == subjectUid && it.deleted }
                ?: refuse(ErrorCode.VALIDATION_ERROR, NOT_DELETED)
            insertSubject(uid, old.title, QueueRules.lastRank(rows), now)
            old.workspaceUid?.let { saveWorkspace(uid, it) }
            old.prefix?.let { savePrefix(uid, it) }
            val lanes = BoardRules.lanes(rows, subjectUid).associate { lane ->
                lane.uid to LaneRow(ids.newId(), uid, lane.title, lane.state, lane.rank)
            }
            lanes.values.forEach { insertLane(it, now) }
            val first = lanes.values.first().uid
            val tasks = rows.tasks.filter { !it.deleted && it.subjectUid == subjectUid }
            val copies = tasks.associate { it.uid to ids.newId() }
            restored += copies.entries.associate { it.value to it.key }
            tasks.forEach { task ->
                val parent = task.notes.parentUid?.let { copies[it] }
                copyTask(
                    task,
                    copies.getValue(task.uid),
                    lanes[task.laneUid]?.uid ?: first,
                    task.rank,
                    parent,
                    now,
                    uid,
                )
            }
            if (QueueRules.current(rows) == null) saveCurrent(uid)
        }.let { answer ->
            when (answer) {
                is Result.Fail -> answer
                is Result.Ok -> Result.Ok(Restored(answer.data, uid), answer.warnings)
            }
        }
    }

    /** Links a subject to a workspace of this device, or to none. */
    suspend fun linkWorkspace(subjectUid: String, workspaceId: Int?): Result<PlanView> {
        val prepared = session.identify(workspaceId)
        return when (prepared) {
            is Result.Fail -> prepared

            is Result.Ok -> session.changing {
                requireSubject(subjectUid)
                saveWorkspace(subjectUid, prepared.data)
            }
        }
    }

    suspend fun cardHistories(from: String?, to: String?): Result<List<CardHistory>> = session.histories(from, to)

    suspend fun period(from: String?, to: String?): Result<Pair<Long?, Long?>> = session.period(from, to)

    /** Folds or unfolds the band on this device. */
    suspend fun foldBand(collapsed: Boolean): Result<PlanView> {
        val saved = session.saveBandCollapsed(collapsed)
        return if (saved is Result.Fail) saved else session.load()
    }

    /** Marks the current subject as seen now and makes the next one the current. */
    suspend fun advance(): Result<Advanced> {
        var undo: AdvanceUndo? = null
        val result = session.changing { now ->
            val rows = rows()
            val current = QueueRules.current(rows) ?: refuse(ErrorCode.VALIDATION_ERROR, EMPTY_QUEUE)
            undo = AdvanceUndo(current.uid, current.title, current.seenAt)
            saveSeen(current.uid, now)
            saveCurrent(QueueRules.after(rows, current).uid)
        }
        return when (result) {
            is Result.Fail -> result
            is Result.Ok -> Result.Ok(Advanced(result.data, checkNotNull(undo)))
        }
    }

    /** Takes an advance back: the subject left is the current again, seen when it had been seen before. */
    suspend fun undoAdvance(undo: AdvanceUndo): Result<PlanView> = session.changing {
        requireQueued(undo.subjectUid)
        saveSeen(undo.subjectUid, undo.seenAt)
        saveCurrent(undo.subjectUid)
    }

    /** Makes a subject the current one, without counting the one left as seen. */
    suspend fun makeCurrent(subjectUid: String): Result<PlanView> = session.changing {
        requireQueued(subjectUid)
        saveCurrent(subjectUid)
    }

    private fun PlanningWriter.requireQueued(subjectUid: String) {
        if (QueueRules.queue(rows()).none { it.uid == subjectUid }) refuse(ErrorCode.VALIDATION_ERROR, NOT_QUEUED)
    }

    /** Before the current subject leaves the queue, the one after it becomes the current. */
    private fun PlanningWriter.moveOn(leaving: String) {
        val rows = rows()
        val current = QueueRules.current(rows)?.takeIf { it.uid == leaving } ?: return
        saveCurrent(QueueRules.after(rows, current).uid)
    }
}
