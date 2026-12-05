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
private const val CODE_GROUP = 4
private const val CODE_LENGTH = 12

/**
 * Synchronization as the app uses it: turning it on and off, pairing, choosing what goes where and
 * exchanging. The port is open (and the device announced) only while it is on.
 */
@Suppress("TooManyFunctions")
class SyncEngine(
    private val identity: Identity,
    private val state: SyncState,
    kept: HistoryStore,
    private val snapshots: SnapshotStore,
    private val catalog: WorkspaceCatalog,
    private val planning: PlanningLog,
    private val connector: PeerConnector,
    private val server: SyncServer,
    private val discovery: Discovery,
    private val window: PairingWindow,
    private val proofs: PairingProofs,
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
    private val nearby = mutableMapOf<String, DiscoveredPeer>()
    private val lastAuto = mutableMapOf<String, Long>()
    private val mutableStatus =
        MutableStateFlow(SyncStatus(false, identity.name, null, emptyList(), emptyList(), null))
    private var port: Int? = null
    private var last: LastExchange? = null
    private val history = ExchangeHistory(kept, ids, nowMs)
    private val cleanup = Cleanup(state, catalog)
    private val runner =
        SyncRunner(identity, state, snapshots, catalog, planning, links, connector, nowMs, { port }, history, cleanup)
    private val host = SyncHost(
        identity,
        state,
        snapshots,
        links,
        catalog,
        planning,
        nowMs,
        window,
        proofs,
        appVersion,
        ::pullRequested,
        { scope.launch { refresh() } },
        history,
        cleanup,
    )

    override val status: StateFlow<SyncStatus> = mutableStatus

    override suspend fun start() {
        if (state.enabled()) listen() else refresh()
    }

    override suspend fun stop() = stopListening()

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
        nearby[peer.deviceId] = peer
        val device = state.paired().firstOrNull { it.deviceId == peer.deviceId }
        if (device == null) {
            refresh()
            return
        }
        seen[device.deviceId] = peer.address
        refresh()
        val due = nowMs() - (lastAuto[device.deviceId] ?: Long.MIN_VALUE / 2) >= AUTO_SYNC_GAP_MS
        if (due && (planning.exists() || anyLinked(device.deviceId))) {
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

    override suspend fun offerPairing(): PairingInvite {
        val listening = port ?: throw SyncException(SyncErrorCode.SYNC_SETUP, "Turn synchronization on first.")
        val where = localHost() ?: throw SyncException(SyncErrorCode.SYNC_SETUP, "This device is not on a network.")
        val (secret, expires) = window.open()
        val address = "$where:$listening"
        val offer = PairingOffer(address, identity.fingerprint, secret, identity.deviceId, identity.name, expires)
        return PairingInvite(secret.chunked(CODE_GROUP).joinToString("-"), address, offer.toText(), expires)
    }

    override suspend fun pair(offerOrCode: String, address: PeerAddress?): PairedDevice {
        val text = offerOrCode.trim()
        return if (text.startsWith("mind-sync:")) pairWithOffer(text) else pairWithCode(text, address)
    }

    private suspend fun pairWithOffer(text: String): PairedDevice {
        val offer = when (val read = readPairingOffer(text, nowMs())) {
            is OfferResult.Valid -> read.offer
            is OfferResult.Refused -> throw SyncException(read.code, "The pairing code is not valid.")
        }
        val address = PeerAddress(offer.address.substringBeforeLast(':'), offer.address.substringAfterLast(':').toInt())
        return runPairing(address, offer.fingerprint, offer.secret)
    }

    private suspend fun pairWithCode(typed: String, address: PeerAddress?): PairedDevice {
        val secret = typed.filter { it.isLetterOrDigit() }.uppercase()
        if (secret.length < CODE_LENGTH || address == null) {
            throw SyncException(SyncErrorCode.OFFER_INVALID, "The pairing code is not valid.")
        }
        return runPairing(address, null, secret)
    }

    /** The two proofs of the pairing: this device sends its own and checks the one that comes back. */
    private suspend fun runPairing(address: PeerAddress, pinned: String?, secret: String): PairedDevice {
        var serverFingerprint = pinned
        val reply = connector.connect(address, pinned).pair { observed ->
            serverFingerprint = observed
            val proof = proofs.proof(secret, observed, identity.fingerprint, PROOF_CLIENT)
            PairRequest(proof, identity.deviceId, identity.name, identity.fingerprint, port)
        }
        val fingerprint = checkNotNull(serverFingerprint)
        if (!sameText(reply.proof, proofs.proof(secret, fingerprint, identity.fingerprint, PROOF_SERVER))) {
            throw SyncException(SyncErrorCode.PAIR_REFUSED, "The device did not prove it knows the pairing code.")
        }
        val device = PairedDevice(reply.deviceId, reply.name, fingerprint, address)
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
        return current ?: ids.newId().also { snapshots.enable(workspace.folder, it) }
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
        val outcome = if (address == null) {
            DeviceOutcome(device.deviceId, device.name, emptyList(), "Device not found on the network.")
        } else {
            try {
                runner.exchange(device, address)
            } catch (error: SyncException) {
                DeviceOutcome(device.deviceId, device.name, emptyList(), error.message, error.code)
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                DeviceOutcome(device.deviceId, device.name, emptyList(), error.message ?: "Could not reach the device.")
            }
        }
        if (outcome.problem != null) history.failed(Subject(device.deviceId, device.name), unreached(outcome))
        remember(device, address, outcome)
        return outcome
    }

    /** Why no workspace was exchanged with a device, in words for the person. */
    private fun unreached(outcome: DeviceOutcome): String {
        val why = outcome.problem?.takeIf { outcome.refusal in EXPLAINED_REFUSALS }
            ?: "Não foi possível conectar ao aparelho"
        return "${why.trimEnd('.')}. $UNCHANGED"
    }

    /** Keeps the address that worked and whether the exchange failed, for the screens to say so. */
    private suspend fun remember(device: PairedDevice, address: PeerAddress?, outcome: DeviceOutcome) {
        val failure = outcome.problem ?: outcome.workspaces.firstOrNull { it.action == SyncAction.FAILED }
            ?.let { "${it.name}: ${it.message ?: "failed"}" }
        val current = state.paired().firstOrNull { it.deviceId == device.deviceId } ?: return
        state.save(
            if (failure == null) {
                current.copy(address = address ?: current.address, lastSyncAtMs = nowMs(), problem = null)
            } else {
                current.copy(problem = SyncProblem(failure, nowMs()))
            },
        )
    }

    private fun noteChanges(outcomes: List<DeviceOutcome>) {
        for (outcome in outcomes) {
            val pulled = outcome.workspaces.filter { it.action == SyncAction.PULLED }.map { it.name }
            if (pulled.isNotEmpty()) last = LastExchange(outcome.name, nowMs(), pulled)
        }
    }

    override suspend fun history(): SyncHistory = history.read()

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
            DeviceView(
                device.deviceId,
                device.name,
                device.deviceId in seen,
                device.lastSyncAtMs,
                device.problem,
                rows,
                offered,
            )
        }
        val paired = state.paired().map { it.deviceId }.toSet()
        val around = nearby.values.filter {
            it.deviceId !in paired
        }.map { NearbyView(it.deviceId, it.name, it.address) }
        mutableStatus.value = SyncStatus(state.enabled(), identity.name, port, devices, around, last)
    }
}
