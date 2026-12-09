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

/** How many versions that lost a conflict a database keeps of each kind of row. */
const val LOST_PER_KIND = 100

/** How many lost versions a list reads at most. */
const val LOST_LISTED = 1_000

/**
 * A version of a row that lost to a concurrent one and was set aside here. [version] is what it was, [replacedAtMs]
 * when it was replaced; [current] is the row as it is now, or `null` when it is not here any more.
 */
data class LostRow(val version: RowChange, val replacedAtMs: Long, val current: RowChange?)

/** Why a lost version could not be brought back; nothing was changed. */
enum class RestoreRefusal {
    /** The version is not in the list any more. */
    GONE,

    /** The row it belongs to was deleted, and a deletion stays whatever is written over it. */
    DELETED,

    /** What the version belongs to (a topic, a folder, a subject, a lane…) is deleted or not here. */
    PARENT,

    /** Its name is now the name of another live topic, folder or collection. */
    NAME_TAKEN,
}

/** The answer to bringing a lost version back. [about] names what is in the way, when something is. */
sealed interface Restoration {
    data object Done : Restoration

    data class Refused(val why: RestoreRefusal, val about: String? = null) : Restoration
}

/**
 * The original file a material names: [storedPath] inside the workspace folder, and the SHA-256 and size the row
 * carries (`null` until the device that has the file computes them). [deleted] when the material was deleted.
 */
data class OriginalRow(
    val uid: String,
    val materialId: Int,
    val title: String,
    val storedPath: String,
    val sha256: String?,
    val size: Long?,
    val deleted: Boolean,
)

/** The hash already computed of an original file of this device, valid while its size and date stay the same. */
data class CachedOriginal(val storedPath: String, val sha256: String, val size: Long, val modifiedMs: Long)

/** The log of changes of one database, as it is exchanged with other devices. Every operation is atomic. */
@Suppress("TooManyFunctions") // one function per operation of the log, and the originals its materials name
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

    /** The versions that lost to a concurrent one and were set aside, newest first; at most [limit]. */
    fun lost(limit: Int = LOST_LISTED): List<LostRow>

    /**
     * Brings back the version that lost, listed under [replacedAtMs], as a new change of this device: it then wins
     * everywhere. What was valid until now is set aside in its place and a copy of the database is kept first. It is
     * refused, changing nothing, when what the version belongs to is deleted or missing, when its name is another live
     * row's, or when the row was deleted.
     */
    fun restore(entity: String, uid: String, replacedAtMs: Long): Restoration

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

    /** The original files the materials of this database name; none for a database without materials. */
    fun originals(): List<OriginalRow> = emptyList()

    /**
     * Records the hash and size of the original of the material [uid] as a change of this device, only while the row
     * is live and still names [storedPath]; answers whether the row changed.
     */
    fun setOriginal(uid: String, storedPath: String, sha256: String, size: Long): Boolean = false

    /** The hashes this device already computed of its original files, by stored path. */
    fun cachedOriginals(): Map<String, CachedOriginal> = emptyMap()

    /** Keeps the hash of an original file of this device; it is never exchanged. */
    fun cacheOriginal(original: CachedOriginal) = Unit
}

/** An open database whose changes can be exchanged while the app keeps using it. */
interface ExchangingStore {
    /** Runs [block] over the log of this database; no other read or write happens meanwhile. */
    suspend fun <T> exchanging(block: (ChangeLog) -> T): T
}
