/*
 * Filename: SnapshotStore.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** The sync state of one workspace folder: its identity across devices, its vector and its schema revision. */
data class LocalSyncState(
    val syncId: String?,
    val vector: VersionVector,
    val schemaRevision: String,
    val summary: SyncSummary? = null,
)

/** What replacing a database left behind. */
data class AppliedSnapshot(val backupPath: String)

/** A download in progress into a temporary file. Closing it without using it throws the file away. */
interface Incoming :
    ByteSink,
    AutoCloseable

/**
 * What the sync engine needs from the files of the workspaces: snapshots to send, bytes to receive, and the one
 * careful operation that replaces a database. Workspaces are named by their folder in the data folder. Failures are
 * [SyncException]s.
 */
interface SnapshotStore {
    /** The sync state of the workspace; `syncId` is `null` while synchronization was never turned on for it. */
    suspend fun stateOf(folder: String): LocalSyncState

    /** Gives the workspace its [syncId] and counts this device's first change in its vector. */
    suspend fun enable(folder: String, syncId: String, deviceId: String)

    /** A consistent copy of the database, kept for a few minutes under the id of the manifest returned. */
    suspend fun create(folder: String, name: String): SnapshotManifest

    /**
     * Keeps the data of the workspace and makes its vector the merge of its own and [remote] plus one change of
     * [deviceId], so the other side sees this one as newer (the person chose to keep this version).
     */
    suspend fun keepLocal(folder: String, remote: VersionVector, deviceId: String)

    /** Streams a snapshot made by [create]; `SNAPSHOT_GONE` when it is unknown or has expired. */
    suspend fun readSnapshot(snapshotId: String, sink: ByteSink)

    /** Streams an image file of the workspace. */
    suspend fun readFile(folder: String, hash: String, sink: ByteSink)

    /** The files of [manifest] this workspace does not have. */
    suspend fun missingFiles(folder: String, manifest: SnapshotManifest): List<ManifestFile>

    /** Where a download for this workspace goes. */
    suspend fun openIncoming(folder: String): Incoming

    /** Checks a downloaded file against [file] and puts it in the files of the workspace. */
    suspend fun storeFile(folder: String, file: ManifestFile, incoming: Incoming)

    /**
     * Replaces the database of the workspace with the downloaded snapshot, or changes nothing. The workspace must
     * not be open in this process. The database that goes away is kept in a safety copy.
     */
    suspend fun apply(folder: String, manifest: SnapshotManifest, incoming: Incoming): AppliedSnapshot
}
