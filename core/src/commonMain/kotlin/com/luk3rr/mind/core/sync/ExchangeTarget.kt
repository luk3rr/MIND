/*
 * Filename: ExchangeTarget.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val IMAGE = "image"

private fun stringOf(change: RowChange, name: String) = (change.values[name] as? JsonPrimitive)?.contentOrNull

/** The files of the pictures that [batch] brings. */
private fun picturesOf(batch: ChangeBatch): List<ManifestFile> = batch.changes
    .filter { it.entity == IMAGE && stringOf(it, "deleted_at") == null }
    .map {
        ManifestFile(it.uid, checkNotNull(stringOf(it, "ext")), checkNotNull(stringOf(it, "bytes")).toLong())
    }

/** One database of this device that is merged with the same one of a peer. */
internal interface ExchangeTarget {
    val syncId: String

    /** What the outcomes and the history call it. */
    val name: String

    suspend fun revision(): String

    suspend fun <T> exchanging(block: (ChangeLog) -> T): T

    /** The whole content of the copy of the peer, for when there is no position to read it from. */
    suspend fun contentFrom(client: PeerClient, reader: LogHead, nowMs: Long): ChangeBatch

    /** Fetches the files the rows of [batch] refer to and this device does not have. */
    suspend fun fetchFilesOf(client: PeerClient, batch: ChangeBatch) = Unit
}

/** The planning or the collections: small enough for the whole content to travel as changes. */
internal class SharedTarget(override val syncId: String, override val name: String, private val log: SharedLog) :
    ExchangeTarget {
    suspend fun exists() = log.exists()

    override suspend fun revision() = log.revision

    override suspend fun <T> exchanging(block: (ChangeLog) -> T) = log.exchanging(block)

    override suspend fun contentFrom(client: PeerClient, reader: LogHead, nowMs: Long) =
        client.changes(syncId, ChangesRequest(reader, since = null, nowMs = nowMs))
}

/** A workspace both devices have: its whole content comes as a copy of the database, and pictures go with it. */
internal class WorkspaceTarget(
    private val snapshots: SnapshotStore,
    private val catalog: WorkspaceCatalog,
    val workspace: LocalWorkspace,
    override val syncId: String,
) : ExchangeTarget {
    override val name = workspace.name

    override suspend fun revision() = snapshots.stateOf(workspace.folder).schemaRevision

    override suspend fun <T> exchanging(block: (ChangeLog) -> T) = catalog.exchanging(workspace, block)

    override suspend fun contentFrom(client: PeerClient, reader: LogHead, nowMs: Long): ChangeBatch {
        val manifest = client.createSnapshot(syncId, SnapshotRequest(nowMs))
        return downloaded(client, manifest) { snapshots.contentOf(manifest, it, reader.writer) }
    }

    override suspend fun fetchFilesOf(client: PeerClient, batch: ChangeBatch) = fetch(client, picturesOf(batch))

    /** Downloads the database of [manifest] and hands it to [use]. */
    suspend fun <T> downloaded(client: PeerClient, manifest: SnapshotManifest, use: suspend (Incoming) -> T): T =
        snapshots.openIncoming(workspace.folder).use {
            client.download(manifest.snapshotId, it)
            use(it)
        }

    suspend fun fetch(client: PeerClient, files: List<ManifestFile>) {
        for (file in snapshots.missingFiles(workspace.folder, files)) {
            snapshots.openIncoming(workspace.folder).use { incoming ->
                client.file(syncId, file.hash, incoming)
                snapshots.storeFile(workspace.folder, file, incoming)
            }
        }
    }
}
