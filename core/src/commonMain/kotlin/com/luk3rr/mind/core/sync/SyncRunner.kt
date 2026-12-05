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
    snapshots: SnapshotStore,
    catalog: WorkspaceCatalog,
    private val links: LocalLinks,
    private val connector: PeerConnector,
    private val nowMs: () -> Long,
    serverPort: () -> Int?,
) {
    private val exchange = WorkspaceExchange(snapshots, catalog, nowMs, serverPort)

    /** What each device offers and this one does not have, as of the last exchange. */
    val offered = mutableMapOf<String, List<WorkspaceEntry>>()

    suspend fun exchange(device: PairedDevice, address: PeerAddress): DeviceOutcome {
        val client = connector.connect(address, device.fingerprint)
        val hello = client.hello()
        if (hello.protocol != SYNC_PROTOCOL || hello.deviceId != device.deviceId) {
            throw SyncException(
                SyncErrorCode.PROTOCOL_VERSION,
                "O outro aparelho usa outra versão da sincronização. Atualize o MIND nos dois",
            )
        }
        requireSameClock(hello.nowMs, nowMs())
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
        val mine = local.firstOrNull { it.state.syncId == entry.syncId }?.workspace
        val wanted = mine != null || state.isLinked(device.deviceId, entry.syncId)
        return if (!wanted) {
            null
        } else {
            guarded(entry) {
                if (mine ==
                    null
                ) {
                    exchange.firstCopy(client, entry)
                } else {
                    exchange.merge(client, mine, entry)
                }
            }
        }
    }

    private suspend fun guarded(entry: WorkspaceEntry, block: suspend () -> SyncAction): WorkspaceOutcome = try {
        WorkspaceOutcome(entry.syncId, entry.name, block())
    } catch (error: SyncException) {
        WorkspaceOutcome(entry.syncId, entry.name, SyncAction.FAILED, error.message)
    }
}
