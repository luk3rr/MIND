/*
 * Filename: backup/BackupPorts.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.backup

import com.luk3rr.mind.core.importing.ZipFileInfo

/** Where the bytes of a backup go: a file the person named, written a piece at a time. */
interface ByteSink {
    suspend fun write(bytes: ByteArray, length: Int)
}

/** Where the bytes of a backup come from: a file the person chose, read a piece at a time. */
interface ByteSource : AutoCloseable {
    /** The name of the file, where the device tells it. */
    val name: String? get() = null

    /** Fills [buffer] as far as it can and says how many bytes it put there; -1 at the end. */
    suspend fun read(buffer: ByteArray): Int
}

/** A backup copied aside and opened: the members it lists, one of them read, and all of them unpacked. */
interface StagedArchive : AutoCloseable {
    /** The files (not the folders) of the archive, in the order it lists them. */
    val members: List<ZipFileInfo>

    /** The bytes of a member, or `null` when it would unpack to more than [limit] bytes. */
    fun read(name: String, limit: Long): ByteArray?

    /** Unpacks every member but the manifest under [directory]; `false` when the real bytes pass [budget]. */
    suspend fun extract(directory: String, budget: Long): Boolean
}

/** The zip of a workspace folder, which the platform writes and reads. */
interface WorkspaceArchives {
    /** Writes the zip: the manifest, a consistent copy of the database, then the files of the workspace. */
    suspend fun write(folder: String, manifestJson: String, sink: ByteSink)

    /** Copies [source] aside and opens it as a zip; `null` when it is not one. */
    suspend fun stage(source: ByteSource): StagedArchive?

    /**
     * Writes the same zip as `deleted-workspaces/<name>` of the data folder (numbered when the name is taken) and
     * answers where it is. The file gets its name only once it is whole; when it cannot be made this throws.
     */
    suspend fun keep(folder: String, manifestJson: String, name: String): String
}
