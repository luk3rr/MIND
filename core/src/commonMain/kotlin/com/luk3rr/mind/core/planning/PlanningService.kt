/*
 * Filename: planning/PlanningService.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.PlanningWriter
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.text.trimJs
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val MAX_PLAN_TITLE = 120

private const val NOT_WRITABLE = "O planejamento está somente para leitura: nada foi alterado."
private const val NOT_QUEUED = "Este assunto não está mais na fila."
private const val NO_SUBJECT = "Este assunto não existe mais."
private const val EMPTY_QUEUE = "A fila não tem assuntos."

/** The lanes a subject starts with. */
private val STARTING_LANES =
    listOf("A fazer" to LaneState.TODO, "Fazendo" to LaneState.DOING, "Feito" to LaneState.DONE)

/**
 * The use cases of the study planning over `planning.db`. Each action is one transaction. The database is made on the
 * first write, so looking at an empty planning leaves the data folder as it was.
 */
@Suppress("TooManyFunctions") // one function per thing the person can do with the planning
internal class PlanningService(
    factory: StoreFactory,
    dataDir: String,
    migrations: List<String>,
    private val nowMs: Clock,
    private val tz: TzOffset,
    private val ids: IdSource,
    private val device: PlanningDevice,
    /** Whether the data folder may be written: it is the app's own copy and no other app holds it. */
    private val writable: suspend () -> Boolean,
) : AutoCloseable {
    private val lock = Mutex()
    private val database = PlanningDatabase(factory, dataDir, migrations, nowMs)

    suspend fun load(): Result<PlanView> = lock.withLock {
        guarded("Não foi possível abrir o planejamento") {
            val canWrite = writable()
            val rows = if (database.exists()) database.store(canWrite).rows() else PlanRows()
            Result.Ok(view(rows, canWrite))
        }
    }

    /** Adds a subject at the end of the queue, with its starting lanes; the first one becomes the current. */
    suspend fun createSubject(rawTitle: String): Result<PlanView> = titled(rawTitle) { title ->
        changing { now ->
            val rows = rows()
            val uid = ids.newId()
            insertSubject(uid, title, QueueRules.lastRank(rows), now)
            var rank: String? = null
            for ((name, state) in STARTING_LANES) {
                rank = Ranks.between(rank, null)
                insertLane(NewLane(ids.newId(), uid, name, state, rank), now)
            }
            if (QueueRules.current(rows) == null) saveCurrent(uid)
        }
    }

    suspend fun renameSubject(subjectUid: String, rawTitle: String): Result<PlanView> = titled(rawTitle) { title ->
        changing {
            requireSubject(subjectUid)
            renameSubject(subjectUid, title)
        }
    }

    /** Moves a subject one place up or down the queue; the current one stays the current. */
    suspend fun moveSubject(subjectUid: String, up: Boolean): Result<PlanView> = changing {
        requireQueued(subjectUid)
        val rows = rows()
        // The pointer is written down before the order changes, so it does not depend on the old places.
        QueueRules.current(rows)?.let { if (it.uid != rows.currentUid) saveCurrent(it.uid) }
        QueueRules.moved(rows, subjectUid, up).forEach { (uid, rank) -> saveRank(uid, rank) }
    }

    /** Takes a subject out of the queue, keeping what it has; when it was the current, the next one becomes it. */
    suspend fun completeSubject(subjectUid: String): Result<PlanView> = changing { now ->
        requireQueued(subjectUid)
        moveOn(subjectUid)
        saveCompleted(subjectUid, now)
    }

    /** Puts a concluded subject back in its place of the queue. */
    suspend fun returnSubject(subjectUid: String): Result<PlanView> = changing {
        requireSubject(subjectUid)
        val empty = QueueRules.current(rows()) == null
        saveCompleted(subjectUid, null)
        if (empty) saveCurrent(subjectUid)
    }

    suspend fun deleteSubject(subjectUid: String): Result<PlanView> = changing { now ->
        requireSubject(subjectUid)
        moveOn(subjectUid)
        deleteSubject(subjectUid, now)
    }

    /** Links a subject to a workspace of this device, or to none. */
    suspend fun linkWorkspace(subjectUid: String, workspaceId: Int?): Result<PlanView> {
        val prepared: Result<String?> = lock.withLock {
            if (!writable()) return@withLock fail(ErrorCode.VALIDATION_ERROR, NOT_WRITABLE)
            guarded("Não foi possível ligar o workspace") { Result.Ok(workspaceId?.let { device.identify(it) }) }
        }
        return when (prepared) {
            is Result.Fail -> prepared

            is Result.Ok -> changing {
                requireSubject(subjectUid)
                saveWorkspace(subjectUid, prepared.data)
            }
        }
    }

    /** Folds or unfolds the band on this device. */
    suspend fun foldBand(collapsed: Boolean): Result<PlanView> {
        val saved: Result<Unit> = lock.withLock {
            guarded("Não foi possível guardar a escolha") { device.saveBandCollapsed(collapsed) }
        }
        return if (saved is Result.Fail) saved else load()
    }

    /** Marks the current subject as seen now and makes the next one the current. */
    suspend fun advance(): Result<Advanced> {
        var undo: AdvanceUndo? = null
        val result = changing { now ->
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
    suspend fun undoAdvance(undo: AdvanceUndo): Result<PlanView> = changing {
        requireQueued(undo.subjectUid)
        saveSeen(undo.subjectUid, undo.seenAt)
        saveCurrent(undo.subjectUid)
    }

    /** Makes a subject the current one, without counting the one left as seen. */
    suspend fun makeCurrent(subjectUid: String): Result<PlanView> = changing {
        requireQueued(subjectUid)
        saveCurrent(subjectUid)
    }

    private fun PlanningWriter.requireQueued(subjectUid: String) {
        if (QueueRules.queue(rows()).none { it.uid == subjectUid }) refuse(ErrorCode.VALIDATION_ERROR, NOT_QUEUED)
    }

    private fun PlanningWriter.requireSubject(subjectUid: String) {
        if (rows().subjects.none { it.uid == subjectUid && !it.deleted }) {
            refuse(ErrorCode.VALIDATION_ERROR, NO_SUBJECT)
        }
    }

    /** Before the current subject leaves the queue, the one after it becomes the current. */
    private fun PlanningWriter.moveOn(leaving: String) {
        val rows = rows()
        val current = QueueRules.current(rows)?.takeIf { it.uid == leaving } ?: return
        saveCurrent(QueueRules.after(rows, current).uid)
    }

    /** Runs [action] with the name trimmed, once it is one a subject may have. */
    private suspend fun titled(raw: String, action: suspend (String) -> Result<PlanView>): Result<PlanView> {
        val title = trimJs(raw)
        val problem = when {
            title.isEmpty() -> "Dê um nome ao assunto."
            title.length > MAX_PLAN_TITLE -> "Use até $MAX_PLAN_TITLE caracteres."
            else -> return action(title)
        }
        return fail(ErrorCode.VALIDATION_ERROR, problem, listOf(FieldError("title", problem)))
    }

    /** Runs one action in one transaction and answers the planning as it is after it. */
    private suspend fun changing(block: PlanningWriter.(now: String) -> Unit): Result<PlanView> = lock.withLock {
        if (!writable()) return@withLock fail(ErrorCode.VALIDATION_ERROR, NOT_WRITABLE)
        guarded("Não foi possível gravar o planejamento") {
            val instant = nowMs()
            val now = Iso.format(instant)
            database.createIfMissing()
            val rows = database.store(canWrite = true).write(instant) {
                block(now)
                rows()
            }
            Result.Ok(view(rows, writable = true))
        }
    }

    private suspend fun view(rows: PlanRows, writable: Boolean): PlanView {
        val wanted = rows.subjects.filter { !it.deleted }.mapNotNull { it.workspaceUid }.toSet()
        val context = ViewContext(writable, nowMs(), tz, device.linked(wanted), device.bandCollapsed())
        return QueueRules.view(rows, context)
    }

    private suspend fun <T> guarded(what: String, block: suspend () -> Result<T>): Result<T> = try {
        block()
    } catch (refused: Refused) {
        refused.failure
    } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
        database.close()
        fail(ErrorCode.OPEN_FAILED, "$what: ${error.message}")
    }

    override fun close() = database.close()
}
