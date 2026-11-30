/*
 * Filename: FileSnapshotStore.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.RandomIds
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.sync.AppliedSnapshot
import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.Incoming
import com.luk3rr.mind.core.sync.LocalSyncState
import com.luk3rr.mind.core.sync.ManifestFile
import com.luk3rr.mind.core.sync.SnapshotManifest
import com.luk3rr.mind.core.sync.SnapshotStore
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.VersionVector
import com.luk3rr.mind.data.workspace.WorkspaceDatabase
import java.io.File

/** How long a snapshot waits to be downloaded. */
private const val SNAPSHOT_LIFETIME_MS = 5 * 60_000L

private class Held(val file: File, val createdAtMs: Long)

private fun sendFile(file: File, sink: ByteSink) = file.copyTo(sink)

/**
 * The snapshots of the workspaces in a data folder, over plain files and the bundled SQLite. [onStep] lets a test
 * stop the replacement of a database at a given step.
 */
@Suppress("TooManyFunctions")
class FileSnapshotStore(
    private val dataDir: String,
    known: KnownMigrations,
    private val nowMs: () -> Long,
    private val ids: IdSource = RandomIds,
    onStep: (ApplyStep) -> Unit = {},
) : SnapshotStore {
    private val held = mutableMapOf<String, Held>()
    private val applier = SnapshotApplier(dataDir, known, nowMs, onStep)

    private fun workspaceDir(folder: String) = File(dataDir, "workspaces/$folder")

    override suspend fun stateOf(folder: String): LocalSyncState {
        val driver = readOnlyDriver(File(workspaceDir(folder), "workspace.db").path)
        try {
            val database = WorkspaceDatabase(driver)
            return LocalSyncState(
                database.syncId(),
                database.syncVector(),
                driver.appliedMigrationIds().lastOrNull().orEmpty(),
                driver.summary(),
            )
        } finally {
            driver.close()
        }
    }

    override suspend fun enable(folder: String, syncId: String, deviceId: String) {
        val driver = writableDriver(File(workspaceDir(folder), "workspace.db").path)
        try {
            WorkspaceDatabase(driver).transaction { WorkspaceDatabase(driver).enableSync(syncId, deviceId) }
        } finally {
            driver.close()
        }
    }

    override suspend fun keepLocal(folder: String, remote: VersionVector, deviceId: String) {
        val driver = writableDriver(File(workspaceDir(folder), "workspace.db").path)
        try {
            WorkspaceDatabase(driver).transaction { WorkspaceDatabase(driver).keepLocalSync(remote, deviceId) }
        } finally {
            driver.close()
        }
    }

    override suspend fun create(folder: String, name: String): SnapshotManifest {
        val state = stateOf(folder)
        val syncId =
            state.syncId ?: throw SyncException(SyncErrorCode.SYNC_OFF, "Synchronization is off for this workspace.")
        dropExpired()
        val id = ids.newId()
        val file = File(workspaceDir(folder), "sync-tmp/$id.db").also { it.absoluteFile.parentFile?.mkdirs() }
        vacuumInto(File(workspaceDir(folder), "workspace.db").path, file.path)
        held[id] = Held(file, nowMs())
        val vector = readOnlyDriver(file.path).let { WorkspaceDatabase(it).syncVector().also { _ -> it.close() } }
        return SnapshotManifest(
            snapshotId = id,
            syncId = syncId,
            name = name,
            schemaRevision = state.schemaRevision,
            vector = vector,
            dbSize = file.length(),
            dbSha256 = sha256Hex(file),
            files = listImages(workspaceDir(folder)),
        )
    }

    private fun dropExpired() {
        val now = nowMs()
        held.entries.removeAll { (_, snapshot) ->
            (now - snapshot.createdAtMs >= SNAPSHOT_LIFETIME_MS).also { if (it) snapshot.file.delete() }
        }
    }

    override suspend fun readSnapshot(snapshotId: String, sink: ByteSink) {
        dropExpired()
        val snapshot = held[snapshotId] ?: throw SyncException(SyncErrorCode.SNAPSHOT_GONE, "The snapshot is gone.")
        sendFile(snapshot.file, sink)
    }

    override suspend fun readFile(folder: String, hash: String, sink: ByteSink) {
        val name = imagesDir(workspaceDir(folder)).listFiles().orEmpty().firstOrNull { it.name.startsWith("$hash.") }
        val valid = name != null && imageName(hash, name.extension) == name.name
        if (!valid) throw SyncException(SyncErrorCode.SNAPSHOT_GONE, "The file is not here.")
        sendFile(checkNotNull(name), sink)
    }

    override suspend fun missingFiles(folder: String, manifest: SnapshotManifest): List<ManifestFile> =
        manifest.files.filter { !File(imagesDir(workspaceDir(folder)), imageName(it.hash, it.ext)).exists() }

    override suspend fun openIncoming(folder: String): Incoming =
        FileIncoming(File(workspaceDir(folder), "sync-tmp/in-${ids.newId()}.part"))

    override suspend fun storeFile(folder: String, file: ManifestFile, incoming: Incoming) {
        val download = incoming as FileIncoming
        download.finish()
        val name = imageName(file.hash, file.ext)
        if (download.file.length() != file.size || sha256Hex(download.file) != file.hash) {
            throw SyncException(SyncErrorCode.HASH_MISMATCH, "The file received does not match its hash.")
        }
        download.file.replaceAtomically(File(imagesDir(workspaceDir(folder)), name))
    }

    override suspend fun apply(folder: String, manifest: SnapshotManifest, incoming: Incoming): AppliedSnapshot =
        applier.apply(workspaceDir(folder), manifest, incoming as FileIncoming)
}
