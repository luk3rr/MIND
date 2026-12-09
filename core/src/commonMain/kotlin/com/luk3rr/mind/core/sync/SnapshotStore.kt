/*
 * Filename: SnapshotStore.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** The sync state of one workspace folder: its identity across devices and the revision of its format. */
data class LocalSyncState(val syncId: String?, val schemaRevision: String)

/** What replacing a database left behind. */
data class AppliedSnapshot(val backupPath: String)

/** A download in progress into a temporary file. Closing it without using it throws the file away. */
interface Incoming :
    ByteSink,
    AutoCloseable

/**
 * What the sync engine needs from the files of the workspaces: whole copies to send and to receive, and their image
 * files. Workspaces are named by their folder in the data folder. Failures are [SyncException]s.
 */
interface SnapshotStore {
    /** The sync state of the workspace; `syncId` is `null` while synchronization was never turned on for it. */
    suspend fun stateOf(folder: String): LocalSyncState

    /** Gives the workspace its [syncId]; one it already has stays. */
    suspend fun enable(folder: String, syncId: String)

    /** A consistent copy of the database, kept for a few minutes under the id of the manifest returned. */
    suspend fun create(folder: String, name: String): SnapshotManifest

    /** Streams a snapshot made by [create]; `SNAPSHOT_GONE` when it is unknown or has expired. */
    suspend fun readSnapshot(snapshotId: String, sink: ByteSink)

    /** Streams an image file of the workspace from its byte [from] on; `FILE_MISSING` when it is not here. */
    suspend fun readFile(folder: String, hash: String, sink: ByteSink, from: Long = 0)

    /** Which of [files] this workspace does not have. */
    suspend fun missingFiles(folder: String, files: List<ManifestFile>): List<ManifestFile>

    /** Where a download for this workspace goes. */
    suspend fun openIncoming(folder: String): Incoming

    /** Checks a downloaded file against [file] and puts it in the files of the workspace. */
    suspend fun storeFile(folder: String, file: ManifestFile, incoming: Incoming)

    /** The whole content of a downloaded snapshot, to be merged into a workspace the reader already has. */
    suspend fun contentOf(manifest: SnapshotManifest, incoming: Incoming, readerWriter: String): ChangeBatch

    /**
     * Replaces the database of a workspace just made with the downloaded snapshot, as a copy with a log of its own,
     * or changes nothing. The workspace must not be open in this process. The database that goes away is kept.
     */
    suspend fun apply(folder: String, manifest: SnapshotManifest, incoming: Incoming): AppliedSnapshot
}
