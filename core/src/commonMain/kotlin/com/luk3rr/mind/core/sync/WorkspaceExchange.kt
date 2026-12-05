/*
 * Filename: WorkspaceExchange.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.abs

private const val IMAGE = "image"

internal const val UNCHANGED = "Nada foi alterado neste aparelho"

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

/** How far an exchange of one workspace got, for what the history says when it fails. */
private class Progress(var arrived: Boolean = false)

private fun failureText(error: Exception, arrived: Boolean): String {
    val why = (error as? SyncException)?.message ?: "A troca falhou: ${error.message}"
    return if (arrived) {
        "Os dados chegaram, mas a troca não terminou. $why"
    } else {
        "${why.trimEnd('.')}. $UNCHANGED"
    }
}

/** The exchange of one workspace, from the side that started it. */
internal class WorkspaceExchange(
    private val snapshots: SnapshotStore,
    private val catalog: WorkspaceCatalog,
    private val nowMs: () -> Long,
    private val serverPort: () -> Int?,
    private val history: ExchangeHistory,
    private val cleanup: Cleanup,
) {
    /**
     * Exchanges the workspace of [entry] with [device]: [mine] is the local one, or `null` when this device does not
     * have it. A failure is written in the history and thrown.
     */
    suspend fun run(
        client: PeerClient,
        device: PairedDevice,
        entry: WorkspaceEntry,
        mine: LocalWorkspace?,
    ): SyncAction {
        val subject = Subject(device.deviceId, device.name, entry.syncId, mine?.name ?: entry.name)
        val progress = Progress()
        return try {
            if (mine == null) {
                firstCopy(client, subject, entry, progress)
            } else {
                val action = merge(client, subject, mine, entry, progress)
                cleanup.after(device.deviceId, mine, entry.syncId, entry.log.logId)
                action
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            history.failed(subject, failureText(error, progress.arrived))
            throw error
        }
    }

    /** A workspace this device does not have arrives as a whole copy. */
    private suspend fun firstCopy(
        client: PeerClient,
        subject: Subject,
        entry: WorkspaceEntry,
        progress: Progress,
    ): SyncAction {
        val workspace = catalog.create(entry.name)
        val manifest = client.createSnapshot(entry.syncId, SnapshotRequest(nowMs()))
        requireSameFormat(snapshots.stateOf(workspace.folder).schemaRevision, manifest.schemaRevision)
        fetchFiles(client, workspace, entry.syncId, manifest.files)
        downloaded(client, workspace, manifest) {
            catalog.closed(workspace) { snapshots.apply(workspace.folder, manifest, it) }
        }
        val (head, content) = catalog.exchanging(workspace) { it.head() to it.export(null, "") }
        val items = itemsCopied(content)
        progress.arrived = true
        history.received(subject, items, wholeCopy = true)
        head.born?.let {
            client.result(entry.syncId, ExchangeResult(head.logId, it.seq, applied = true, items = items))
        }
        return SyncAction.PULLED
    }

    /** Merges what the peer has into a workspace both devices have, then asks it to take what it lacks. */
    private suspend fun merge(
        client: PeerClient,
        subject: Subject,
        workspace: LocalWorkspace,
        entry: WorkspaceEntry,
        progress: Progress,
    ): SyncAction {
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
        val items = itemsOf(merged)
        progress.arrived = !items.isEmpty
        history.received(subject, items, wholeCopy = since == null)
        if (since == null || batch.changes.isNotEmpty()) {
            client.result(entry.syncId, ExchangeResult(mine.logId, batch.upTo, applied = true, items = items))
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
