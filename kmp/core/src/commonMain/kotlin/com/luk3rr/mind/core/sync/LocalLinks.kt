/*
 * Filename: LocalLinks.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** A workspace of this device that takes part in synchronization. */
internal data class LinkedWorkspace(val workspace: LocalWorkspace, val state: LocalSyncState)

/** Which local workspace has which sync id, and which of them go to which device. */
internal class LocalLinks(
    private val state: SyncState,
    private val snapshots: SnapshotStore,
    private val catalog: WorkspaceCatalog,
) {
    /** Every local workspace that already has a sync id. */
    suspend fun known(): List<LinkedWorkspace> = catalog.list().mapNotNull { workspace ->
        val local = snapshots.stateOf(workspace.folder)
        local.takeIf { it.syncId != null }?.let { LinkedWorkspace(workspace, it) }
    }

    /** The workspaces that go to [deviceId]. */
    suspend fun linkedTo(deviceId: String): List<LinkedWorkspace> =
        known().filter { state.isLinked(deviceId, checkNotNull(it.state.syncId)) }

    /** The workspace that goes to [deviceId] under [syncId]; `SYNC_OFF` when there is none. */
    suspend fun find(deviceId: String, syncId: String): LinkedWorkspace =
        linkedTo(deviceId).firstOrNull { it.state.syncId == syncId }
            ?: throw SyncException(SyncErrorCode.SYNC_OFF, "This workspace is not turned on for that device.")
}
