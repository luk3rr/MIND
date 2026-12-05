/*
 * Filename: WorkspaceExchange.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.abs

private const val IMAGE = "image"

private const val FAR_CLOCKS =
    "Os relógios dos dois aparelhos diferem em mais de 5 minutos. Confira a data e a hora nos dois"

private const val FUTURE_CHANGE =
    "Chegou uma mudança com data no futuro. Confira a data e a hora nos dois aparelhos"

private const val OTHER_FORMAT =
    "Os dois aparelhos guardam os dados em formatos diferentes. Atualize o MIND nos dois"

private const val SAME_WRITER =
    "Os dois aparelhos gravam com a mesma identificação, como depois de copiar a pasta de dados inteira. " +
        "Apague o arquivo writer-id da pasta de um deles"

private const val INCOMPLETE = "A troca chegou incompleta; a próxima compara o conteúdo inteiro"

internal fun requireSameClock(theirs: Long, mine: Long) {
    if (abs(theirs - mine) > CLOCK_TOLERANCE_MS) throw SyncException(SyncErrorCode.CLOCK_SKEW, FAR_CLOCKS)
}

private fun requireSameFormat(here: String, there: String) {
    if (here != there) throw SyncException(SyncErrorCode.SCHEMA_DIFFERENT, OTHER_FORMAT)
}

private fun stringOf(change: RowChange, name: String) = (change.values[name] as? JsonPrimitive)?.contentOrNull

/** The files of the pictures that [batch] brings. */
private fun picturesOf(batch: ChangeBatch): List<ManifestFile> = batch.changes
    .filter { it.entity == IMAGE && stringOf(it, "deleted_at") == null }
    .map {
        ManifestFile(it.uid, checkNotNull(stringOf(it, "ext")), checkNotNull(stringOf(it, "bytes")).toLong())
    }

/** The exchange of one workspace, from the side that started it. */
internal class WorkspaceExchange(
    private val snapshots: SnapshotStore,
    private val catalog: WorkspaceCatalog,
    private val nowMs: () -> Long,
    private val serverPort: () -> Int?,
) {
    /** A workspace this device does not have arrives as a whole copy. */
    suspend fun firstCopy(client: PeerClient, entry: WorkspaceEntry): SyncAction {
        val workspace = catalog.create(entry.name)
        val manifest = client.createSnapshot(entry.syncId, SnapshotRequest(nowMs()))
        requireSameFormat(snapshots.stateOf(workspace.folder).schemaRevision, manifest.schemaRevision)
        fetchFiles(client, workspace, entry.syncId, manifest.files)
        downloaded(client, workspace, manifest) {
            catalog.closed(workspace) { snapshots.apply(workspace.folder, manifest, it) }
        }
        val head = catalog.exchanging(workspace) { it.head() }
        head.born?.let { client.result(entry.syncId, ExchangeResult(head.logId, it.seq, applied = true)) }
        return SyncAction.PULLED
    }

    /** Merges what the peer has into a workspace both devices have, then asks it to take what it lacks. */
    suspend fun merge(client: PeerClient, workspace: LocalWorkspace, entry: WorkspaceEntry): SyncAction {
        val mine = catalog.exchanging(workspace) {
            it.repairClock()
            it.head()
        }
        requireSameFormat(snapshots.stateOf(workspace.folder).schemaRevision, entry.schemaRevision)
        if (mine.writer == entry.log.writer) throw SyncException(SyncErrorCode.SAME_WRITER, SAME_WRITER)
        val since = catalog.exchanging(workspace) { it.resume(entry.log) }
        val batch = if (since == null) {
            wholeOf(client, workspace, entry, mine.writer)
        } else {
            client.changes(entry.syncId, ChangesRequest(mine, since, nowMs()))
        }
        requireNotAhead(batch)
        fetchFiles(client, workspace, entry.syncId, picturesOf(batch))
        val merged = apply(client, workspace, entry.syncId, mine, batch)
        if (since == null || batch.changes.isNotEmpty()) {
            client.result(entry.syncId, ExchangeResult(mine.logId, batch.upTo, applied = true))
        }
        // After comparing whole contents the peer has to do the same: not all of it is in the log.
        val lacking = since == null || catalog.exchanging(workspace) { it.pending(entry.log) }
        if (lacking) client.requestPull(entry.syncId, serverPort() ?: 0)
        return when {
            merged.applied.isNotEmpty() -> SyncAction.PULLED
            lacking -> SyncAction.ASKED_PEER
            else -> SyncAction.NOTHING
        }
    }

    private suspend fun apply(
        client: PeerClient,
        workspace: LocalWorkspace,
        syncId: String,
        mine: LogHead,
        batch: ChangeBatch,
    ): Merged.Whole = when (val merged = catalog.exchanging(workspace) { it.merge(batch) }) {
        is Merged.Whole -> merged

        is Merged.Waiting -> {
            client.result(syncId, ExchangeResult(mine.logId, batch.upTo, applied = false, message = INCOMPLETE))
            throw SyncException(SyncErrorCode.EXCHANGE_INCOMPLETE, INCOMPLETE)
        }
    }

    private suspend fun wholeOf(
        client: PeerClient,
        workspace: LocalWorkspace,
        entry: WorkspaceEntry,
        writer: String,
    ): ChangeBatch {
        val manifest = client.createSnapshot(entry.syncId, SnapshotRequest(nowMs()))
        return downloaded(client, workspace, manifest) { snapshots.contentOf(manifest, it, writer) }
    }

    private fun requireNotAhead(batch: ChangeBatch) {
        val limit = nowMs() + CLOCK_TOLERANCE_MS
        if (batch.changes.any { it.stamp > limit }) throw SyncException(SyncErrorCode.CLOCK_SKEW, FUTURE_CHANGE)
    }

    private suspend fun <T> downloaded(
        client: PeerClient,
        workspace: LocalWorkspace,
        manifest: SnapshotManifest,
        use: suspend (Incoming) -> T,
    ): T = snapshots.openIncoming(workspace.folder).use {
        client.download(manifest.snapshotId, it)
        use(it)
    }

    private suspend fun fetchFiles(
        client: PeerClient,
        workspace: LocalWorkspace,
        syncId: String,
        files: List<ManifestFile>,
    ) {
        for (file in snapshots.missingFiles(workspace.folder, files)) {
            snapshots.openIncoming(workspace.folder).use { incoming ->
                client.file(syncId, file.hash, incoming)
                snapshots.storeFile(workspace.folder, file, incoming)
            }
        }
    }
}
