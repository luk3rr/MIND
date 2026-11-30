/*
 * Filename: SyncRunner.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** The client side of the exchange: compares with a device and moves data in the direction that is right. */
internal class SyncRunner(
    private val identity: Identity,
    private val state: SyncState,
    private val snapshots: SnapshotStore,
    private val catalog: WorkspaceCatalog,
    private val links: LocalLinks,
    private val connector: PeerConnector,
    private val nowMs: () -> Long,
    private val serverPort: () -> Int?,
) {
    /** What each device offers and this one does not have, as of the last exchange. */
    val offered = mutableMapOf<String, List<WorkspaceEntry>>()

    suspend fun exchange(device: PairedDevice, address: PeerAddress): DeviceOutcome {
        val client = connector.connect(address, device.fingerprint)
        val hello = client.hello()
        if (hello.protocol != SYNC_PROTOCOL || hello.deviceId != device.deviceId) {
            throw SyncException(SyncErrorCode.PROTOCOL_VERSION, "That device speaks another protocol version.")
        }
        val remote = client.workspaces()
        val local = links.linkedTo(device.deviceId)
        offered[device.deviceId] = remote.filter { entry -> local.none { it.state.syncId == entry.syncId } }
        val outcomes = remote.mapNotNull { entry -> outcomeFor(client, device, entry, local) }
        return DeviceOutcome(device.deviceId, device.name, outcomes)
    }

    private suspend fun outcomeFor(
        client: PeerClient,
        device: PairedDevice,
        entry: WorkspaceEntry,
        local: List<LinkedWorkspace>,
    ): WorkspaceOutcome? {
        val mine = local.firstOrNull { it.state.syncId == entry.syncId }
        val wanted = mine != null || state.isLinked(device.deviceId, entry.syncId)
        return if (!wanted) null else guarded(entry) { decide(client, device, entry, mine) }
    }

    private suspend fun guarded(entry: WorkspaceEntry, block: suspend () -> SyncAction): WorkspaceOutcome = try {
        WorkspaceOutcome(entry.syncId, entry.name, block())
    } catch (error: SyncException) {
        WorkspaceOutcome(entry.syncId, entry.name, SyncAction.FAILED, error.message)
    }

    private suspend fun decide(
        client: PeerClient,
        device: PairedDevice,
        entry: WorkspaceEntry,
        mine: LinkedWorkspace?,
    ): SyncAction {
        if (mine == null) {
            pull(client, device.deviceId, catalog.create(entry.name), entry.syncId)
            return SyncAction.PULLED
        }
        return when (mine.state.vector.compareTo(entry.vector)) {
            SyncDecision.EQUAL -> SyncAction.NOTHING

            SyncDecision.REMOTE_NEWER -> pull(client, device.deviceId, mine.workspace, entry.syncId).let {
                SyncAction.PULLED
            }

            SyncDecision.LOCAL_NEWER -> askPeer(client, entry.syncId, mine.state.vector)

            SyncDecision.CONFLICT -> conflict(device, entry, mine)
        }
    }

    private suspend fun askPeer(client: PeerClient, syncId: String, vector: VersionVector): SyncAction {
        client.requestPull(syncId, vector, serverPort() ?: 0)
        return SyncAction.ASKED_PEER
    }

    private suspend fun conflict(device: PairedDevice, entry: WorkspaceEntry, mine: LinkedWorkspace): SyncAction {
        state.saveConflict(
            PendingConflict(
                device.deviceId,
                entry.syncId,
                mine.workspace.name,
                mine.state.vector,
                entry.vector,
                nowMs(),
                mine.state.summary,
                entry.summary,
            ),
        )
        return SyncAction.CONFLICT
    }

    /** Downloads the snapshot (and the files it needs) and puts it in place of the workspace. */
    suspend fun pull(client: PeerClient, deviceId: String, workspace: LocalWorkspace, syncId: String) {
        val manifest = client.createSnapshot(syncId)
        for (file in snapshots.missingFiles(workspace.folder, manifest)) {
            snapshots.openIncoming(workspace.folder).use { incoming ->
                client.file(syncId, file.hash, incoming)
                snapshots.storeFile(workspace.folder, file, incoming)
            }
        }
        snapshots.openIncoming(workspace.folder).use { incoming ->
            client.download(manifest.snapshotId, incoming)
            catalog.closed(workspace) { snapshots.apply(workspace.folder, manifest, incoming) }
        }
        state.clearConflict(deviceId, syncId)
    }

    /** Applies the choice of the person for a conflict. */
    suspend fun resolve(device: PairedDevice, address: PeerAddress, syncId: String, keep: KeepVersion) {
        val client = connector.connect(address, device.fingerprint)
        val mine = links.find(device.deviceId, syncId)
        when (keep) {
            KeepVersion.REMOTE -> pull(client, device.deviceId, mine.workspace, syncId)

            KeepVersion.LOCAL -> {
                val remote = client.workspaces().first { it.syncId == syncId }
                snapshots.keepLocal(mine.workspace.folder, remote.vector, identity.deviceId)
                askPeer(client, syncId, snapshots.stateOf(mine.workspace.folder).vector)
            }
        }
        state.clearConflict(device.deviceId, syncId)
    }
}
