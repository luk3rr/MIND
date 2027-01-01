/*
 * Filename: acervo/AcervoSession.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.planning.Refused
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.AcervoWriter
import com.luk3rr.mind.core.store.BookProgressRow
import com.luk3rr.mind.core.store.BookSessionRow
import com.luk3rr.mind.core.store.InkRow
import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.ExchangingStore
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val NOT_WRITABLE = "O acervo está somente para leitura: nada foi alterado."

/**
 * The open catalog shared by its use cases: one action at a time, each in one transaction. The database is made on
 * the first write, so looking at the catalog of a folder that has none leaves it as it was.
 */
internal class AcervoSession(
    private val database: AcervoDatabase,
    private val nowMs: Clock,
    /** Whether the data folder may be written: it is the app's own copy and no other app holds it. */
    private val writable: suspend () -> Boolean,
) : AutoCloseable {
    private val lock = Mutex()

    /** What the catalog holds, and whether it may be changed; nothing when there is no database yet. */
    suspend fun read(): Result<Pair<AcervoRows, Boolean>> = lock.withLock {
        guarded("Não foi possível abrir o acervo") {
            val canWrite = writable()
            val rows = if (database.exists()) database.store(canWrite).rows() else AcervoRows()
            Result.Ok(rows to canWrite)
        }
    }

    /** The drawings on a book; none while there is no database yet. */
    suspend fun ink(bookUid: String): Result<List<InkRow>> = lock.withLock {
        guarded("Não foi possível abrir as anotações") {
            Result.Ok(if (database.exists()) database.store(writable()).ink(bookUid) else emptyList())
        }
    }

    /** The intervals of reading, the newest first; none while there is no database yet. */
    suspend fun readingSessions(firstDay: String): Result<List<BookSessionRow>> = lock.withLock {
        guarded("Não foi possível ler o tempo de leitura") {
            Result.Ok(if (database.exists()) database.store(writable()).sessions(firstDay) else emptyList())
        }
    }

    /** When each book marked as read was marked; nothing while there is no database yet. */
    suspend fun readStamps(): Result<Map<String, Long>> = lock.withLock {
        guarded("Não foi possível ler as datas de leitura") {
            Result.Ok(if (database.exists()) database.store(writable()).readStamps() else emptyMap())
        }
    }

    /** What was read of each book from [firstDay] on; nothing while there is no database yet. */
    suspend fun pageProgress(firstDay: String): Result<List<BookProgressRow>> = lock.withLock {
        guarded("Não foi possível ler o avanço de leitura") {
            Result.Ok(if (database.exists()) database.store(writable()).pageProgress(firstDay) else emptyList())
        }
    }

    /** Runs one action in one transaction; a refusal inside it keeps nothing. */
    suspend fun <T> changing(block: AcervoWriter.(now: String) -> T): Result<T> = lock.withLock {
        if (!writable()) return@withLock fail(ErrorCode.VALIDATION_ERROR, NOT_WRITABLE)
        guarded("Não foi possível gravar o acervo") {
            val instant = nowMs()
            val now = Iso.format(instant)
            database.createIfMissing()
            Result.Ok(database.store(canWrite = true).write(instant) { block(now) })
        }
    }

    /**
     * Runs [block] over the log of changes of the catalog, made first when there is none; no other action of the
     * catalog runs meanwhile.
     */
    suspend fun <T> exchanging(block: (ChangeLog) -> T): T = lock.withLock {
        if (!writable()) throw SyncException(SyncErrorCode.FOLDER_NOT_CLAIMED, NOT_WRITABLE)
        try {
            database.createIfMissing()
            (database.store(canWrite = true) as ExchangingStore).exchanging(block)
        } catch (@Suppress("SwallowedException") refused: Refused) {
            throw SyncException(SyncErrorCode.SCHEMA_NEWER, refused.failure.error.message)
        }
    }

    /** Whether the catalog may be changed now. */
    suspend fun canWrite(): Boolean = writable()

    /** Whether this device has a catalog. */
    suspend fun exists(): Boolean = lock.withLock { database.exists() }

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
