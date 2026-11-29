/*
 * Filename: SyncEngine.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.IdSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val AUTO_SYNC_GAP_MS = 30_000L

/**
 * Synchronization as the app uses it: turning it on and off, pairing, choosing what goes where, exchanging and
 * resolving conflicts. The port is open (and the device announced) only while it is on.
 */
@Suppress("TooManyFunctions")
class SyncEngine(
    private val identity: Identity,
    private val state: SyncState,
    private val snapshots: SnapshotStore,
    private val catalog: WorkspaceCatalog,
    private val connector: PeerConnector,
    private val server: SyncServer,
    private val discovery: Discovery,
    private val window: PairingWindow,
    private val ids: IdSource,
    private val scope: CoroutineScope,
    private val nowMs: () -> Long,
    private val appVersion: String = "",
    /** This device's address on the local network, for the pairing offer; `null` when it has none. */
    private val localHost: () -> String? = { null },
) : SyncApi {
    private val gate = Mutex()
    private val links = LocalLinks(state, snapshots, catalog)
    private val seen = mutableMapOf<String, PeerAddress>()
    private val lastAuto = mutableMapOf<String, Long>()
    private val mutableStatus = MutableStateFlow(SyncStatus(false, identity.name, null, emptyList(), emptyList(), null))
    private var port: Int? = null
    private var last: LastExchange? = null
    private val runner = SyncRunner(identity, state, snapshots, catalog, links, connector, nowMs) { port }
    private val host = SyncHost(identity, state, snapshots, links, window, appVersion, ::pullRequested) {
        scope.launch { refresh() }
    }

    override val status: StateFlow<SyncStatus> = mutableStatus

    override suspend fun start() {
        if (state.enabled()) listen() else refresh()
    }

    override suspend fun setEnabled(on: Boolean) {
        state.setEnabled(on)
        if (on) listen() else stopListening()
    }

    private suspend fun listen() {
        if (port == null) {
            port = server.start(host)
            discovery.announce(checkNotNull(port), identity.deviceId, identity.name)
            scope.launch { discovery.find().collect { found(it) } }
        }
        refresh()
    }

    private suspend fun stopListening() {
        discovery.stopAnnounce()
        server.stop()
        port = null
        window.close()
        refresh()
    }

    private suspend fun found(peer: DiscoveredPeer) {
        val device = state.paired().firstOrNull { it.deviceId == peer.deviceId } ?: return
        seen[device.deviceId] = peer.address
        refresh()
        val due = nowMs() - (lastAuto[device.deviceId] ?: Long.MIN_VALUE / 2) >= AUTO_SYNC_GAP_MS
        if (due && anyLinked(device.deviceId)) {
            lastAuto[device.deviceId] = nowMs()
            syncNow(device.deviceId)
        }
    }

    private suspend fun anyLinked(deviceId: String) = links.known().any {
        state.isLinked(deviceId, checkNotNull(it.state.syncId))
    }

    private fun pullRequested(deviceId: String, address: PeerAddress) {
        seen[deviceId] = address
        scope.launch { syncNow(deviceId) }
    }

    override suspend fun offerPairing(): String {
        val listening = port ?: throw SyncException(SyncErrorCode.SYNC_OFF, "Turn synchronization on first.")
        val where = localHost() ?: throw SyncException(SyncErrorCode.SYNC_OFF, "This device is not on a network.")
        val (secret, expires) = window.open()
        val offer =
            PairingOffer("$where:$listening", identity.fingerprint, secret, identity.deviceId, identity.name, expires)
        return offer.toText()
    }

    override suspend fun pair(offerText: String): PairedDevice {
        val offer = when (val read = readPairingOffer(offerText, nowMs())) {
            is OfferResult.Valid -> read.offer
            is OfferResult.Refused -> throw SyncException(read.code, "The pairing code is not valid.")
        }
        val address = PeerAddress(offer.address.substringBeforeLast(':'), offer.address.substringAfterLast(':').toInt())
        val request = PairRequest(offer.secret, identity.deviceId, identity.name, identity.fingerprint, port)
        val reply = connector.connect(address, offer.fingerprint).pair(request)
        val device = PairedDevice(reply.deviceId, reply.name, offer.fingerprint, address)
        state.save(device)
        refresh()
        return device
    }

    override suspend fun forget(deviceId: String) {
        state.forget(deviceId)
        seen.remove(deviceId)
        refresh()
    }

    override suspend fun syncIdOf(workspaceId: Int): String {
        val workspace = catalog.list().first { it.id == workspaceId }
        val current = snapshots.stateOf(workspace.folder).syncId
        return current ?: ids.newId().also { snapshots.enable(workspace.folder, it, identity.deviceId) }
    }

    override suspend fun link(deviceId: String, syncId: String, linked: Boolean) {
        state.setLinked(deviceId, syncId, linked)
        refresh()
    }

    override suspend fun syncNow(deviceId: String?): List<DeviceOutcome> = gate.withLock {
        val devices = state.paired().filter { deviceId == null || it.deviceId == deviceId }
        val outcomes = devices.map { exchangeWith(it) }
        noteChanges(outcomes)
        refresh()
        outcomes
    }

    private suspend fun exchangeWith(device: PairedDevice): DeviceOutcome {
        val address = seen[device.deviceId] ?: device.address
            ?: return DeviceOutcome(device.deviceId, device.name, emptyList(), "Device not found on the network.")
        return try {
            runner.exchange(device, address).also {
                state.save(device.copy(address = address, lastSyncAtMs = nowMs()))
            }
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            DeviceOutcome(device.deviceId, device.name, emptyList(), error.message ?: "Could not reach the device.")
        }
    }

    private fun noteChanges(outcomes: List<DeviceOutcome>) {
        for (outcome in outcomes) {
            val pulled = outcome.workspaces.filter { it.action == SyncAction.PULLED }.map { it.name }
            if (pulled.isNotEmpty()) last = LastExchange(outcome.name, nowMs(), pulled)
        }
    }

    override suspend fun setAddress(deviceId: String, host: String, port: Int) {
        val device = state.paired().first { it.deviceId == deviceId }
        val address = PeerAddress(host, port)
        val hello = connector.connect(address, device.fingerprint).hello()
        if (hello.deviceId != deviceId) {
            throw SyncException(SyncErrorCode.NOT_PAIRED, "That address belongs to another device.")
        }
        seen[deviceId] = address
        state.save(device.copy(address = address))
        refresh()
    }

    override suspend fun resolve(deviceId: String, syncId: String, keep: KeepVersion) = gate.withLock {
        val device = state.paired().first { it.deviceId == deviceId }
        val address = seen[deviceId] ?: device.address
            ?: throw SyncException(SyncErrorCode.NOT_PAIRED, "Device not found on the network.")
        runner.resolve(device, address, syncId, keep)
        refresh()
    }

    private suspend fun refresh() {
        val local = catalog.list()
        val devices = state.paired().map { device ->
            val rows = local.map { workspace ->
                val syncId = snapshots.stateOf(workspace.folder).syncId
                LinkView(
                    workspace.id,
                    workspace.name,
                    syncId,
                    syncId != null && state.isLinked(device.deviceId, syncId),
                )
            }
            val offered = runner.offered[device.deviceId].orEmpty().map {
                RemoteView(it.syncId, it.name, state.isLinked(device.deviceId, it.syncId))
            }
            DeviceView(device.deviceId, device.name, device.deviceId in seen, device.lastSyncAtMs, rows, offered)
        }
        mutableStatus.value = SyncStatus(state.enabled(), identity.name, port, devices, state.conflicts(), last)
    }
}
