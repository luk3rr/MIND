/*
 * Filename: planning/PlanningSession.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.collections.CollectionRef
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.PlanningWriter
import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.ExchangingStore
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.text.trimJs
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val MAX_PLAN_TITLE = 120

private const val MINUTE_MS = 60_000L
private const val DAY_MS = 86_400_000L

private const val NOT_WRITABLE = "O planejamento está somente para leitura: nada foi alterado."
private const val NO_PLANNING_TO_CHECK = "Não há planejamento ainda: não dá para simular uma alteração nele."
private const val NO_SUBJECT = "Este assunto não existe mais."

/**
 * In the context of a call, makes every change of the planning in it run and answer as usual but be undone: the
 * transaction is rolled back, so the rules that checked it are the real ones and nothing is kept (not even the log of
 * changes the other devices read).
 */
class PlanningDryRun : kotlin.coroutines.AbstractCoroutineContextElement(Key) {
    companion object Key : kotlin.coroutines.CoroutineContext.Key<PlanningDryRun>
}

/** Thrown inside the transaction of a dry run to undo it, carrying what the planning would be. */
private class Undone(val rows: PlanRows) : RuntimeException()

/** Refuses a change to a subject that is not there. */
internal fun PlanningWriter.requireSubject(subjectUid: String) {
    if (rows().subjects.none { it.uid == subjectUid && !it.deleted }) refuse(ErrorCode.VALIDATION_ERROR, NO_SUBJECT)
}

/**
 * The open planning shared by its use cases: one action at a time, each in one transaction. The database is made on the
 * first write, so looking at an empty planning leaves the data folder as it was.
 */
@Suppress("TooManyFunctions") // one function per way of using the planning under its lock
internal class PlanningSession(
    private val database: PlanningDatabase,
    private val nowMs: Clock,
    private val tz: TzOffset,
    private val device: PlanningDevice,
    /** Names the entries of the history of the cards. */
    private val ids: IdSource,
    /** The collections of workspaces, to filter the subjects by; nothing when there are none. */
    private val collections: suspend () -> List<CollectionRef> = { emptyList() },
    /** Whether the data folder may be written: it is the app's own copy and no other app holds it. */
    private val writable: suspend () -> Boolean,
) : AutoCloseable {
    private val lock = Mutex()

    suspend fun load(): Result<PlanView> = lock.withLock {
        guarded("Não foi possível abrir o planejamento") {
            val canWrite = writable()
            val rows = if (database.exists()) database.store(canWrite).rows() else PlanRows()
            Result.Ok(view(rows, canWrite))
        }
    }

    /**
     * Runs one action in one transaction and answers the planning as it is after it. What it did to the cards is added
     * to their history; [restored] says which cards the action made as copies of archived ones.
     */
    suspend fun changing(
        restored: () -> Map<String, String> = { emptyMap() },
        block: PlanningWriter.(now: String) -> Unit,
    ): Result<PlanView> = lock.withLock {
        if (!writable()) return@withLock fail(ErrorCode.VALIDATION_ERROR, NOT_WRITABLE)
        val dry = currentCoroutineContext()[PlanningDryRun] != null
        val source = currentCoroutineContext()[McpSource]
        if (dry && !database.exists()) return@withLock fail(ErrorCode.VALIDATION_ERROR, NO_PLANNING_TO_CHECK)
        guarded("Não foi possível gravar o planejamento") {
            val instant = nowMs()
            val now = Iso.format(instant)
            database.createIfMissing()
            val rows = try {
                database.store(canWrite = true).write(instant) {
                    val before = rows()
                    block(now)
                    settleCardIds()
                    TaskHistory.between(before, rows(), restored(), now, source, ids::newId).forEach(::insertEvent)
                    if (dry) throw Undone(rows())
                    rows()
                }
            } catch (undone: Undone) {
                undone.rows
            }
            Result.Ok(view(rows, writable = true))
        }
    }

    /** The history of every card, counting the time between [from] and [to] when given. */
    suspend fun histories(from: String?, to: String?): Result<List<CardHistory>> = lock.withLock {
        guarded("Não foi possível abrir o histórico") {
            val (since, until) = window(from, to)
            if (!database.exists()) return@guarded Result.Ok(emptyList())
            val store = database.store(writable())
            Result.Ok(CardTimeline.of(store.rows(), store.events(), nowMs(), since, until))
        }
    }

    suspend fun period(from: String?, to: String?): Result<Pair<Long?, Long?>> =
        guarded("Não foi possível ler o período") { Result.Ok(window(from, to)) }

    private fun window(from: String?, to: String?): Pair<Long?, Long?> =
        from?.let { instant(it, "from", endOfDay = false) } to to?.let { instant(it, "to", endOfDay = true) }

    /** A day of this device, from its first instant or to its last, or an ISO instant as it is. */
    private fun instant(text: String, field: String, endOfDay: Boolean): Long {
        val day = DueDates.isDay(text)
        val written = if (day) "${text}T00:00:00.000Z" else text
        val parsed = runCatching { Iso.parse(written) }.getOrNull()
            ?: refuse(ErrorCode.VALIDATION_ERROR, "$field: use yyyy-mm-dd or an ISO instant in UTC.")
        if (!day) return parsed
        val start = parsed + tz(parsed) * MINUTE_MS
        return if (endOfDay) start + DAY_MS else start
    }

    /** Whether this device has a planning. */
    suspend fun exists(): Boolean = lock.withLock { database.exists() }

    /**
     * Runs [block] over the log of changes of the planning, made first when there is none; no other action of the
     * planning runs meanwhile.
     */
    suspend fun <T> exchanging(block: (ChangeLog) -> T): T = lock.withLock {
        if (!writable()) throw SyncException(SyncErrorCode.FOLDER_NOT_CLAIMED, NOT_WRITABLE)
        try {
            database.createIfMissing()
            val store = database.store(canWrite = true)
            val answer = (store as ExchangingStore).exchanging(block)
            // What arrived may repeat a number or lack one. Nothing is written otherwise: a write calls the peers.
            if (!CardIds.settle(store.rows()).isEmpty) store.write(nowMs()) { settleCardIds() }
            answer
        } catch (@Suppress("SwallowedException") refused: Refused) {
            throw SyncException(SyncErrorCode.SCHEMA_NEWER, refused.failure.error.message)
        }
    }

    /** Gets the identifier by which a subject can lead to a workspace; `null` for no workspace. */
    suspend fun identify(workspaceId: Int?): Result<String?> = lock.withLock {
        if (!writable()) return@withLock fail(ErrorCode.VALIDATION_ERROR, NOT_WRITABLE)
        guarded("Não foi possível ligar o workspace") {
            // A dry run gives no identity to a workspace that has none: a stand-in goes into the undone change.
            val dry = currentCoroutineContext()[PlanningDryRun] != null
            Result.Ok(workspaceId?.let { if (dry) device.existing(it) ?: "dry-run-$it" else device.identify(it) })
        }
    }

    suspend fun saveBandCollapsed(collapsed: Boolean): Result<Unit> = lock.withLock {
        guarded("Não foi possível guardar a escolha") { device.saveBandCollapsed(collapsed) }
    }

    /** Runs [block] on the database while no other action of the planning runs. */
    suspend fun <T> alone(what: String, block: suspend (PlanningDatabase) -> Result<T>): Result<T> =
        lock.withLock { guarded(what) { block(database) } }

    /** Like [alone], for what changes the planning: refused while it may not be written. */
    suspend fun <T> replacing(what: String, block: suspend (PlanningDatabase) -> Result<T>): Result<T> = lock.withLock {
        if (!writable()) return@withLock fail(ErrorCode.VALIDATION_ERROR, NOT_WRITABLE)
        guarded(what) { block(database) }
    }

    /** Runs [action] with the name trimmed, once it is one that may be given [to] something. */
    suspend fun titled(raw: String, to: String, action: suspend (String) -> Result<PlanView>): Result<PlanView> =
        when (val title = checkedTitle(raw, to)) {
            is Result.Fail -> title
            is Result.Ok -> action(title.data)
        }

    /** The name trimmed, or why it may not be given [to] something. */
    fun checkedTitle(raw: String, to: String, field: String = "title"): Result<String> {
        val title = trimJs(raw)
        val problem = when {
            title.isEmpty() -> "Dê um nome $to."
            title.length > MAX_PLAN_TITLE -> "Use até $MAX_PLAN_TITLE caracteres."
            else -> return Result.Ok(title)
        }
        return fail(ErrorCode.VALIDATION_ERROR, problem, listOf(FieldError(field, problem)))
    }

    private suspend fun view(rows: PlanRows, writable: Boolean): PlanView {
        val wanted = rows.subjects.filter { !it.deleted }.mapNotNull { it.workspaceUid }.toSet()
        val context = ViewContext(writable, nowMs(), tz, device.linked(wanted), device.bandCollapsed(), collections())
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
