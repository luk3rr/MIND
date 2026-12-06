/*
 * Filename: collections/CollectionsSession.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.planning.Refused
import com.luk3rr.mind.core.store.CollectionRows
import com.luk3rr.mind.core.store.CollectionsWriter
import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.ExchangingStore
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val NOT_WRITABLE = "As coleções estão somente para leitura: nada foi alterado."

/**
 * The open collections shared by their use cases: one action at a time, each in one transaction. The database is made
 * on the first write, so looking at the collections of a folder that has none leaves it as it was.
 */
internal class CollectionsSession(
    private val database: CollectionsDatabase,
    private val nowMs: Clock,
    /** Whether the data folder may be written: it is the app's own copy and no other app holds it. */
    private val writable: suspend () -> Boolean,
) : AutoCloseable {
    private val lock = Mutex()

    /** What the collections hold, and whether they may be changed; nothing when there is no database yet. */
    suspend fun read(): Result<Pair<CollectionRows, Boolean>> = lock.withLock {
        guarded("Não foi possível abrir as coleções") {
            val canWrite = writable()
            val rows = if (database.exists()) database.store(canWrite).rows() else CollectionRows()
            Result.Ok(rows to canWrite)
        }
    }

    /** Runs one action in one transaction; a refusal inside it keeps nothing. */
    suspend fun <T> changing(block: CollectionsWriter.(now: String) -> T): Result<T> = lock.withLock {
        if (!writable()) return@withLock fail(ErrorCode.VALIDATION_ERROR, NOT_WRITABLE)
        guarded("Não foi possível gravar as coleções") {
            val instant = nowMs()
            val now = Iso.format(instant)
            database.createIfMissing()
            Result.Ok(database.store(canWrite = true).write(instant) { block(now) })
        }
    }

    /** Whether this device has collections. */
    suspend fun exists(): Boolean = lock.withLock { database.exists() }

    /**
     * Runs [block] over the log of changes of the collections, made first when there is none; no other action of the
     * collections runs meanwhile.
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

    /** Runs [block] on the database while no other action of the collections runs. */
    suspend fun <T> alone(what: String, block: suspend (CollectionsDatabase) -> Result<T>): Result<T> =
        lock.withLock { guarded(what) { block(database) } }

    /** Like [alone], for what replaces the collections: refused while they may not be written. */
    suspend fun <T> replacing(what: String, block: suspend (CollectionsDatabase) -> Result<T>): Result<T> =
        lock.withLock {
            if (!writable()) return@withLock fail(ErrorCode.VALIDATION_ERROR, NOT_WRITABLE)
            guarded(what) { block(database) }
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
