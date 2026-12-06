/*
 * Filename: collections/CollectionsCopies.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.StagedArchive
import com.luk3rr.mind.core.store.CollectionsStore

/** The files of the backups of the collections of a data folder; the platform modules implement it. */
@Suppress("TooManyFunctions") // one function per file operation of the backup
interface CollectionsCopies {
    /** Writes the zip of a backup to [sink]: the manifest and a consistent copy of `collections.db`. */
    suspend fun write(manifestJson: String, sink: ByteSink)

    /**
     * Writes the same zip as `collections-backups/<name>.zip` of the data folder and answers where it is. The file gets
     * its name only once it is whole; when it cannot be made this throws.
     */
    suspend fun keep(name: String, manifestJson: String): String

    /** Whether `collections.db` passes the integrity check of the database. */
    suspend fun isSound(): Boolean

    /** Copies the files of `collections.db` as they are to `collections-backups/<name>.db` and answers where. */
    suspend fun keepAsItIs(name: String): String

    /** Removes the copies whose names end in [suffix], but for the [count] with the latest names. */
    suspend fun prune(suffix: String, count: Int)

    /**
     * Unpacks the database of a backup aside, to be examined, replacing whatever was there; `false` when it has more
     * bytes than [budget].
     */
    suspend fun receive(archive: StagedArchive, budget: Long): Boolean

    /** Whether the received database passes the integrity check. */
    suspend fun isReceivedSound(): Boolean

    /** The received database, to be read. */
    suspend fun openReceived(): CollectionsStore

    /** Gets the received database the migrations it lacks (noted at [appliedAt]) and makes it a single file. */
    suspend fun adopt(appliedAt: String)

    /**
     * Puts the received database in the place of `collections.db` in one step. A [sound] one being replaced is first
     * made whole in its own file, so an interruption leaves it or the new one.
     */
    suspend fun install(sound: Boolean)

    /** Removes whatever was received and not installed. */
    suspend fun discard()
}
