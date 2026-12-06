/*
 * Filename: SyncRunner.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.CancellationException

/** The client side of the exchange: compares with a device and moves data in the direction that is right. */
internal class SyncRunner(
    private val identity: Identity,
    private val state: SyncState,
    snapshots: SnapshotStore,
    catalog: WorkspaceCatalog,
    private val shared: SharedDatabases,
    private val links: LocalLinks,
    private val connector: PeerConnector,
    private val nowMs: () -> Long,
    private val serverPort: () -> Int?,
    history: ExchangeHistory,
    cleanup: Cleanup,
    changed: (DataChanged) -> Unit,
) {
    private val exchange = WorkspaceExchange(snapshots, catalog, shared, nowMs, serverPort, history, cleanup, changed)

    /** What each device offers and this one does not have, as of the last exchange. */
    val offered = mutableMapOf<String, List<WorkspaceEntry>>()

    /** The log each device showed for each database in the last exchange, by device and sync id. */
    val peerLogs = mutableMapOf<Pair<String, String>, LogHead>()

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
        remote.forEach { peerLogs[device.deviceId to it.syncId] = it.log }
        val local = links.linkedTo(device.deviceId)
        val (listed, workspaces) = remote.partition { shared.isShared(it.syncId) }
        offered[device.deviceId] = workspaces.filter { entry -> local.none { it.state.syncId == entry.syncId } }
        val outcomes = workspaces.mapNotNull { entry -> outcomeFor(client, device, entry, local) } +
            shared.all.mapNotNull {
                sharedOutcome(client, device, it, listed.singleOrNull { e -> e.syncId == it.syncId })
            }
        return DeviceOutcome(device.deviceId, device.name, outcomes)
    }

    /**
     * The planning and the collections go to every paired device. A device that has one and sees none on the other
     * asks it to come and take it.
     */
    private suspend fun sharedOutcome(
        client: PeerClient,
        device: PairedDevice,
        target: SharedTarget,
        entry: WorkspaceEntry?,
    ) = when {
        entry != null -> guarded(entry.copy(name = target.name)) { exchange.run(client, device, entry, null) }

        target.exists() && serverPort() != null -> {
            client.requestPull(target.syncId, checkNotNull(serverPort()))
            WorkspaceOutcome(target.syncId, target.name, SyncAction.ASKED_PEER)
        }

        else -> null
    }

    private suspend fun outcomeFor(
        client: PeerClient,
        device: PairedDevice,
        entry: WorkspaceEntry,
        local: List<LinkedWorkspace>,
    ): WorkspaceOutcome? {
        val mine = local.firstOrNull { it.state.syncId == entry.syncId }?.workspace
        val wanted = mine != null || state.isLinked(device.deviceId, entry.syncId)
        return if (wanted) guarded(entry) { exchange.run(client, device, entry, mine) } else null
    }

    private suspend fun guarded(entry: WorkspaceEntry, block: suspend () -> SyncAction): WorkspaceOutcome = try {
        WorkspaceOutcome(entry.syncId, entry.name, block())
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
        WorkspaceOutcome(entry.syncId, entry.name, SyncAction.FAILED, error.message)
    }
}
