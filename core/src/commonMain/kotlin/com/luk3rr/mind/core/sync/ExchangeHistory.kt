/*
 * Filename: ExchangeHistory.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.IdSource
import kotlinx.coroutines.CancellationException

/** The device and the workspace an entry of the history is about. */
internal data class Subject(
    val deviceId: String,
    val deviceName: String,
    val syncId: String? = null,
    val what: String? = null,
)

/**
 * Writes down what the exchanges of this device did. An exchange that changed nothing is not listed; a failure always
 * is. A history that cannot be written never makes an exchange fail.
 */
internal class ExchangeHistory(
    private val store: HistoryStore,
    private val ids: IdSource,
    private val nowMs: () -> Long,
) {
    suspend fun read() = SyncHistory(nowMs(), store.read())

    suspend fun received(subject: Subject, items: ExchangeItems, wholeCopy: Boolean = false) {
        if (!items.isEmpty) {
            add(
                entry(subject, Direction.RECEIVED, HistoryResult.DONE).copy(items = items, wholeCopy = wholeCopy),
            )
        }
    }

    /** What the other device is reading; it stays without confirmation until that device says what it did. */
    suspend fun sent(subject: Subject, items: ExchangeItems, wholeCopy: Boolean = false) {
        if (!items.isEmpty || wholeCopy) {
            add(entry(subject, Direction.SENT, HistoryResult.UNCONFIRMED).copy(items = items, wholeCopy = wholeCopy))
        }
    }

    suspend fun failed(subject: Subject, reason: String) =
        add(entry(subject, Direction.RECEIVED, HistoryResult.FAILED).copy(reason = reason))

    /** The device [deviceId] said what it did with the last thing sent to it for the workspace of [result]. */
    suspend fun confirmed(deviceId: String, syncId: String, result: ExchangeResult) = update { entries ->
        val waiting = entries.firstOrNull {
            it.deviceId == deviceId && it.syncId == syncId && it.result == HistoryResult.UNCONFIRMED
        }
        if (waiting == null) {
            entries
        } else {
            entries.mapNotNull { if (it.id == waiting.id) answered(it, result) else it }
        }
    }

    /** The entry after the answer of the other device; `null` when it turned out that nothing changed there. */
    private fun answered(entry: HistoryEntry, result: ExchangeResult): HistoryEntry? = when {
        !result.applied -> entry.copy(result = HistoryResult.FAILED, items = ExchangeItems(), reason = result.message)
        result.items?.isEmpty == true -> null
        else -> entry.copy(result = HistoryResult.DONE, items = result.items ?: entry.items)
    }

    private fun entry(subject: Subject, direction: Direction, result: HistoryResult) = HistoryEntry(
        ids.newId(),
        nowMs(),
        subject.deviceId,
        subject.deviceName,
        direction,
        result,
        subject.syncId,
        subject.what,
    )

    private suspend fun add(entry: HistoryEntry) = update { (listOf(entry) + it).take(HISTORY_LIMIT) }

    private suspend fun update(change: (List<HistoryEntry>) -> List<HistoryEntry>) {
        try {
            store.update(change)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            // The history only tells what happened; the exchange goes on without it.
        }
    }
}
