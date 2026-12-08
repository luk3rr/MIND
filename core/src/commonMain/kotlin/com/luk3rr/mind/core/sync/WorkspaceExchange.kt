/*
 * Filename: WorkspaceExchange.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.CancellationException
import kotlin.math.abs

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

/** How far an exchange of one database got, for what the history says when it fails. */
private class Progress(var arrived: Boolean = false)

private fun failureText(error: Exception, arrived: Boolean): String {
    val why = (error as? SyncException)?.message ?: "A troca falhou: ${error.message}"
    return if (arrived) {
        "Os dados chegaram, mas a troca não terminou. $why"
    } else {
        "${why.trimEnd('.')}. $UNCHANGED"
    }
}

/** The exchange of one database, from the side that started it. */
internal class WorkspaceExchange(
    private val snapshots: SnapshotStore,
    private val catalog: WorkspaceCatalog,
    private val shared: SharedDatabases,
    private val nowMs: () -> Long,
    private val serverPort: () -> Int?,
    private val history: ExchangeHistory,
    private val cleanup: Cleanup,
    private val links: LocalLinks,
    /** Told what an exchange changed here, so the open screens read it again. */
    private val changed: (DataChanged) -> Unit = {},
) {
    /**
     * Exchanges what [entry] names with [device]: [mine] is the local workspace, or `null` when this device does not
     * have it or [entry] is the planning or the collections. A failure is written in the history and thrown.
     */
    suspend fun run(
        client: PeerClient,
        device: PairedDevice,
        entry: WorkspaceEntry,
        mine: LocalWorkspace?,
    ): SyncAction {
        val sharedTarget = shared.find(entry.syncId)
        val name = sharedTarget?.name ?: mine?.name ?: entry.name
        val subject = Subject(device.deviceId, device.name, entry.syncId, name)
        val progress = Progress()
        return try {
            when {
                sharedTarget != null -> merge(client, subject, sharedTarget, entry, progress)

                mine == null -> links.receiving { firstCopy(client, subject, entry, progress) }

                else -> {
                    val target = WorkspaceTarget(snapshots, catalog, mine, entry.syncId)
                    val action = merge(client, subject, target, entry, progress)
                    cleanup.after(device.deviceId, mine, entry.syncId, entry.log.logId)
                    action
                }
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
        val target = WorkspaceTarget(snapshots, catalog, workspace, entry.syncId)
        val manifest = client.createSnapshot(entry.syncId, SnapshotRequest(nowMs()))
        requireSameFormat(target.revision(), manifest.schemaRevision)
        target.fetch(client, manifest.files)
        target.downloaded(client, manifest) {
            catalog.closed(workspace) { snapshots.apply(workspace.folder, manifest, it) }
        }
        val (head, content) = target.exchanging { it.head() to it.export(null, "") }
        val items = itemsCopied(content)
        progress.arrived = true
        history.received(subject, items, wholeCopy = true)
        changed(DataChanged(entry.syncId, workspace.id, content.changes.map { it.entity }.toSet(), null))
        head.born?.let {
            client.result(entry.syncId, ExchangeResult(head.logId, it.seq, applied = true, items = items))
        }
        return SyncAction.PULLED
    }

    /** Merges what the peer has into what both devices have, then asks it to take what it lacks. */
    private suspend fun merge(
        client: PeerClient,
        subject: Subject,
        target: ExchangeTarget,
        entry: WorkspaceEntry,
        progress: Progress,
    ): SyncAction {
        val mine = target.exchanging {
            it.repairClock()
            it.head()
        }
        requireSameFormat(target.revision(), entry.schemaRevision)
        if (mine.writer == entry.log.writer) throw SyncException(SyncErrorCode.SAME_WRITER, SAME_WRITER)
        val since = target.exchanging { it.resume(entry.log) }
        val batch = if (since == null) {
            target.contentFrom(client, mine, nowMs())
        } else {
            client.changes(entry.syncId, ChangesRequest(mine, since, nowMs()))
        }
        requireNotAhead(batch)
        target.fetchFilesOf(client, batch)
        val merged = apply(client, target, mine, batch)
        val items = itemsOf(merged)
        if (merged.applied.isNotEmpty()) {
            changed(dataChangedBy(entry.syncId, (target as? WorkspaceTarget)?.workspace?.id, merged.applied))
        }
        progress.arrived = !items.isEmpty
        history.received(subject, items, wholeCopy = since == null)
        if (since == null || batch.changes.isNotEmpty()) {
            client.result(entry.syncId, ExchangeResult(mine.logId, batch.upTo, applied = true, items = items))
        }
        // After comparing whole contents the peer has to do the same: not all of it is in the log.
        val lacking = since == null || target.exchanging { it.pending(entry.log) }
        if (lacking) client.requestPull(entry.syncId, serverPort() ?: 0)
        return when {
            merged.applied.isNotEmpty() -> SyncAction.PULLED
            lacking -> SyncAction.ASKED_PEER
            else -> SyncAction.NOTHING
        }
    }

    private suspend fun apply(
        client: PeerClient,
        target: ExchangeTarget,
        mine: LogHead,
        batch: ChangeBatch,
    ): Merged.Whole = when (val merged = target.exchanging { it.merge(batch) }) {
        is Merged.Whole -> merged

        is Merged.Waiting -> {
            client.result(target.syncId, ExchangeResult(mine.logId, batch.upTo, applied = false, message = INCOMPLETE))
            throw SyncException(SyncErrorCode.EXCHANGE_INCOMPLETE, INCOMPLETE)
        }
    }

    private fun requireNotAhead(batch: ChangeBatch) {
        val limit = nowMs() + CLOCK_TOLERANCE_MS
        if (batch.changes.any { it.stamp > limit }) throw SyncException(SyncErrorCode.CLOCK_SKEW, FUTURE_CHANGE)
    }
}
