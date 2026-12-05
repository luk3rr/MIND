/*
 * Filename: ChangeLog.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** How far apart the clocks of two devices, or a change and the clock that receives it, may be. */
const val CLOCK_TOLERANCE_MS = 5 * 60_000L

/** What happened to one row when a batch was applied. */
enum class Effect { CREATED, CHANGED, DELETED }

data class Applied(val change: RowChange, val effect: Effect)

/** The result of applying a batch. */
sealed interface Merged {
    /** Everything was applied: the rows that changed here and how many versions that lost were set aside. */
    data class Whole(val applied: List<Applied>, val discarded: Int) : Merged

    /** Something pointed at rows that are not here, so nothing was applied. */
    data class Waiting(val rows: Int) : Merged
}

/** The log of changes of one database, as it is exchanged with other devices. Every operation is atomic. */
interface ChangeLog {
    fun head(): LogHead

    /** The position of the log of [peer] to read from, or `null` when the whole content has to be compared. */
    fun resume(peer: LogHead): Long?

    /**
     * What this copy has to tell the peer written by [peerWriter]: everything when [since] is `null`, else the changes
     * after that position that did not come from the peer itself.
     */
    fun export(since: Long?, peerWriter: String): ChangeBatch

    /**
     * Merges [batch], whole or not at all, keeping a copy of the database first when something in it may be replaced.
     * Applying a batch again changes nothing.
     */
    fun merge(batch: ChangeBatch): Merged

    /** The peer of [peerLog] has the log of this copy up to [upTo]. */
    fun noteSeen(peerLog: String, upTo: Long)

    /** Whether this copy has changes that [peer] is not known to have. */
    fun pending(peer: LogHead): Boolean

    /**
     * Brings back to the present the changes stamped ahead of the clock. Called only after the clock was found to
     * agree with the one of another device: such stamps were then written while the date of this one was wrong.
     */
    fun repairClock()

    /**
     * Empties the text of deleted materials and chats whose deletion every one of [peerLogs] is known to have; the
     * rows stay. It is not a change: each device does it for itself.
     */
    fun empty(peerLogs: List<String>)
}

/** An open database whose changes can be exchanged while the app keeps using it. */
interface ExchangingStore {
    /** Runs [block] over the log of this database; no other read or write happens meanwhile. */
    suspend fun <T> exchanging(block: (ChangeLog) -> T): T
}
