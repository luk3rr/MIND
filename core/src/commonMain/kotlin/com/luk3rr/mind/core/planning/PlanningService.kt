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
private const val NO_SUBJECT = "Este assunto não está mais na fila."
private const val EMPTY_QUEUE = "A fila não tem assuntos."

/** The lanes a subject starts with. */
private val STARTING_LANES =
    listOf("A fazer" to LaneState.TODO, "Fazendo" to LaneState.DOING, "Feito" to LaneState.DONE)

/**
 * The use cases of the study planning over `planning.db`. Each action is one transaction. The database is made on the
 * first write, so looking at an empty planning leaves the data folder as it was.
 */
internal class PlanningService(
    factory: StoreFactory,
    dataDir: String,
    migrations: List<String>,
    private val nowMs: Clock,
    private val tz: TzOffset,
    private val ids: IdSource,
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
    suspend fun createSubject(rawTitle: String): Result<PlanView> {
        val title = trimJs(rawTitle)
        val problem = when {
            title.isEmpty() -> "Dê um nome ao assunto."
            title.length > MAX_PLAN_TITLE -> "Use até $MAX_PLAN_TITLE caracteres."
            else -> null
        }
        if (problem != null) return fail(ErrorCode.VALIDATION_ERROR, problem, listOf(FieldError("title", problem)))
        return changing { now ->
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
        if (QueueRules.queue(rows()).none { it.uid == subjectUid }) refuse(ErrorCode.VALIDATION_ERROR, NO_SUBJECT)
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

    private fun view(rows: PlanRows, writable: Boolean) = QueueRules.view(rows, writable, nowMs(), tz)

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
