/*
 * Filename: History.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.serialization.Serializable

/** How many exchanges the history of a device keeps: the newest ones. */
const val HISTORY_LIMIT = 200

/** The kinds of things the history counts, in the order it shows them. */
enum class HistoryKind {
    MATERIAL,
    CARD,
    QUESTION,
    TOPIC,
    FOLDER,
    REVIEW,
    ANSWER,
    CHAT,
    STUDY_TIME,
    IMAGE,
    SETTING,
    SUBJECT,
    LANE,
    TASK,
    CATEGORY,
    COLLECTION,
    DRAWING,
    OTHER,
}

/** One thing that travelled, by name; [effect] is `null` while the other device did not say what it did with it. */
@Serializable
data class NamedChange(val name: String, val effect: Effect? = null)

/** How many things of one kind travelled, with the names of the first ones; [subjects] are the cards reviewed. */
@Serializable
data class KindSummary(
    val kind: HistoryKind,
    val count: Int,
    val names: List<NamedChange> = emptyList(),
    val subjects: Int = 0,
)

/** What an exchange carried one way; [replaced] counts the versions that lost and were set aside. */
@Serializable
data class ExchangeItems(val kinds: List<KindSummary> = emptyList(), val replaced: Int = 0) {
    val isEmpty: Boolean get() = kinds.isEmpty() && replaced == 0
}

enum class Direction { RECEIVED, SENT }

enum class HistoryResult {
    DONE,
    FAILED,

    /** Sent, and the other device has not said whether it applied it. */
    UNCONFIRMED,
}

/**
 * One line of the history; [atMs] is when the last exchange of the line ended. [syncId] and [what] name the
 * workspace; both are `null` when the exchange with the
 * device failed before reaching one.
 */
@Serializable
data class HistoryEntry(
    val id: String,
    val atMs: Long,
    val deviceId: String,
    val deviceName: String,
    val direction: Direction,
    val result: HistoryResult,
    val syncId: String? = null,
    val what: String? = null,
    val items: ExchangeItems = ExchangeItems(),
    val wholeCopy: Boolean = false,
    val reason: String? = null,
    /** When the first of the exchanges joined in this line began; `null` for a line of one exchange. */
    val fromMs: Long? = null,
)

/** The history, newest first, and the time it was read at. */
data class SyncHistory(val nowMs: Long, val entries: List<HistoryEntry>)

/** Where the history of this device is kept; it never leaves it. */
interface HistoryStore {
    /** The entries, newest first; throws when what is kept cannot be read. */
    suspend fun read(): List<HistoryEntry>

    suspend fun update(change: (List<HistoryEntry>) -> List<HistoryEntry>)
}
