/*
 * Filename: LocalLinks.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.IdSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A workspace of this device that takes part in synchronization, and since when it is here (epoch ms). */
internal data class LinkedWorkspace(val workspace: LocalWorkspace, val state: LocalSyncState, val sinceMs: Long = 0) {
    val syncId: String get() = checkNotNull(state.syncId)
}

/** A workspace deleted here because another device deleted it, and where its backup is. */
internal data class DeletedHere(val workspace: LocalWorkspace, val syncId: String, val backup: String)

/**
 * The workspaces of this device as synchronization sees them. Every workspace goes to every paired device; a
 * workspace deleted on one device is deleted on the others, which keep a backup of it first.
 */
internal class LocalLinks(
    private val state: SyncState,
    private val snapshots: SnapshotStore,
    private val catalog: WorkspaceCatalog,
    private val ids: IdSource,
    private val nowMs: () -> Long,
) {
    private val gate = Mutex()
    private var arriving = 0

    /**
     * Every local workspace, with its sync id: one without gets it here, except while a whole copy is arriving (the
     * new workspace must keep the id it comes with). It also notes which workspaces appeared here and which were
     * deleted here since the last look.
     */
    suspend fun known(): List<LinkedWorkspace> = gate.withLock {
        val all = catalog.list()
        val linked = all.mapNotNull { linkedOrNull(it) }
        // A workspace that could not be read is still here: nothing counts as deleted while one is missing.
        val complete = linked.size == all.size
        val presence = note(linked.map { it.syncId }.toSet(), complete)
        linked.map { it.copy(sinceMs = presence.seen[it.syncId] ?: 0) }
    }

    /** The workspace under [syncId]; `SYNC_OFF` when there is none. */
    suspend fun find(syncId: String): LinkedWorkspace = known().firstOrNull { it.syncId == syncId }
        ?: throw SyncException(SyncErrorCode.SYNC_OFF, "This workspace is not on this device.")

    /**
     * Runs [block] while a whole copy of a workspace arrives, then notes the arrival: a deletion made elsewhere after
     * this moment deletes the copy.
     */
    suspend fun <T> receiving(block: suspend () -> T): T {
        gate.withLock { arriving++ }
        val result = try {
            block()
        } finally {
            gate.withLock { arriving-- }
        }
        known()
        return result
    }

    /** The workspaces deleted here, by sync id, with when. */
    suspend fun deletedHere(): Map<String, Long> {
        known()
        return state.presence().deleted
    }

    /**
     * Whether a workspace this device does not have should arrive from a device that has had it since [sinceMs]: not
     * when it was deleted here after that.
     */
    suspend fun wanted(syncId: String, sinceMs: Long): Boolean = state.presence().deleted[syncId]?.let { sinceMs > it }
        ?: true

    /**
     * Deletes here the workspaces another device deleted after they appeared here (at the same moment counts),
     * keeping a backup of each first, and keeps the deletions to pass on. A workspace whose backup fails stays.
     */
    suspend fun deleteAsThey(theirs: Map<String, Long>): List<DeletedHere> {
        if (theirs.isEmpty()) return emptyList()
        val linked = known()
        return gate.withLock {
            val presence = state.presence()
            val doomed = linked.filter { here -> theirs[here.syncId]?.let { it >= here.sinceMs } == true }
            val gone = doomed.mapNotNull { here ->
                try {
                    DeletedHere(here.workspace, here.syncId, catalog.delete(here.workspace))
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
                    null
                }
            }
            val goneIds = gone.map { it.syncId }.toSet()
            // Kept since after the deletion (a backup imported here): it stays and the deletion is dropped. One whose
            // backup failed keeps the deletion, so the next exchange tries again.
            val staying = linked.map { it.syncId }.toSet() - doomed.map { it.syncId }.toSet()
            val deleted = (presence.deleted.keys + theirs.keys).associateWith { id ->
                maxOf(presence.deleted[id] ?: 0, theirs[id] ?: 0)
            } - staying
            state.savePresence(WorkspacePresence(presence.seen - goneIds, deleted))
            gone
        }
    }

    private suspend fun linkedOrNull(workspace: LocalWorkspace): LinkedWorkspace? = try {
        val local = snapshots.stateOf(workspace.folder)
        when {
            local.syncId != null -> LinkedWorkspace(workspace, local)

            arriving > 0 -> null

            else -> {
                snapshots.enable(workspace.folder, ids.newId())
                LinkedWorkspace(workspace, snapshots.stateOf(workspace.folder))
            }
        }
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
        // A workspace that cannot be read (another format, a damaged file) stays out of the exchange.
        null
    }

    /** Notes what appeared and, when [complete], what is gone; answers the presence as it is now. */
    private suspend fun note(here: Set<String>, complete: Boolean): WorkspacePresence {
        val presence = state.presence()
        val appeared = here - presence.seen.keys
        val gone = if (complete) presence.seen.keys - here else emptySet()
        if (appeared.isEmpty() && gone.isEmpty()) return presence
        val now = nowMs()
        val next = WorkspacePresence(
            seen = presence.seen - gone + appeared.associateWith { now },
            // A workspace back here (a backup imported after it was deleted) is no longer deleted.
            deleted = presence.deleted - appeared + gone.associateWith { now },
        )
        state.savePresence(next)
        return next
    }
}

/** The `entity` of a [DataChanged] that says the workspace itself was deleted here. */
const val WORKSPACE_DELETED: String = "workspace-deleted"

/** Tells the history and the open screens about the workspaces deleted here because another device deleted them. */
internal class DeletionNotes(private val history: ExchangeHistory, private val changed: (DataChanged) -> Unit) {
    suspend fun told(deviceId: String, deviceName: String, gone: List<DeletedHere>): List<WorkspaceOutcome> = gone.map {
        history.deleted(Subject(deviceId, deviceName, it.syncId, it.workspace.name), it.backup)
        changed(DataChanged(it.syncId, it.workspace.id, setOf(WORKSPACE_DELETED), null))
        WorkspaceOutcome(it.syncId, it.workspace.name, SyncAction.DELETED)
    }
}
