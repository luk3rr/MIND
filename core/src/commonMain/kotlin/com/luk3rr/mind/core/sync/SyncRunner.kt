/*
 * Filename: SyncRunner.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.CancellationException

/** The client side of the exchange: compares with a device and moves data in the direction that is right. */
internal class SyncRunner(
    snapshots: SnapshotStore,
    catalog: WorkspaceCatalog,
    private val shared: SharedDatabases,
    private val links: LocalLinks,
    private val connector: PeerConnector,
    private val nowMs: () -> Long,
    private val serverPort: () -> Int?,
    history: ExchangeHistory,
    cleanup: Cleanup,
    private val deletions: DeletionNotes,
    changed: (DataChanged) -> Unit,
) {
    private val exchange =
        WorkspaceExchange(snapshots, catalog, shared, nowMs, serverPort, history, cleanup, links, changed)

    /** The log each device showed for each database in the last exchange, by device and sync id. */
    val peerLogs = mutableMapOf<Pair<String, String>, LogHead>()

    /** Exchanges with [device] at [address], where it just answered [hello]. */
    suspend fun exchange(device: PairedDevice, address: PeerAddress, hello: Hello): DeviceOutcome {
        val client = connector.connect(address, device.fingerprint)
        if (hello.protocol != SYNC_PROTOCOL || hello.deviceId != device.deviceId) {
            throw SyncException(
                SyncErrorCode.PROTOCOL_VERSION,
                "O outro aparelho usa outra versão da sincronização. Atualize o MIND nos dois",
            )
        }
        requireSameClock(hello.nowMs, nowMs())
        // Deletions go first, both ways: a workspace deleted on one side is neither copied back nor exchanged.
        val theirs = client.deletions(Deletions(links.deletedHere())).deleted
        val deleted = deletions.told(device.deviceId, device.name, links.deleteAsThey(theirs))
        val remote = client.workspaces()
        remote.forEach { peerLogs[device.deviceId to it.syncId] = it.log }
        val local = links.known()
        val (listed, workspaces) = remote.partition { shared.isShared(it.syncId) }
        val outcomes = deleted + workspaces.mapNotNull { entry -> outcomeFor(client, device, entry, local) } +
            shared.all.mapNotNull {
                sharedOutcome(client, device, it, listed.singleOrNull { e -> e.syncId == it.syncId })
            } + offered(client, local.filter { mine -> remote.none { it.syncId == mine.syncId } })
        return DeviceOutcome(device.deviceId, device.name, outcomes)
    }

    /**
     * The workspaces of this device the other one does not have: it is asked once to come and take them (it runs a
     * whole exchange, which copies all of them).
     */
    private suspend fun offered(client: PeerClient, lacking: List<LinkedWorkspace>): List<WorkspaceOutcome> {
        val port = serverPort() ?: return emptyList()
        val first = lacking.firstOrNull() ?: return emptyList()
        client.requestPull(first.syncId, port)
        return lacking.map { WorkspaceOutcome(it.syncId, it.workspace.name, SyncAction.ASKED_PEER) }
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
        val mine = local.firstOrNull { it.syncId == entry.syncId }?.workspace
        val wanted = mine != null || links.wanted(entry.syncId, entry.sinceMs)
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
