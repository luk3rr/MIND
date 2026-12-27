/*
 * Filename: SyncEngine.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.IdSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

private const val AUTO_SYNC_GAP_MS = 30_000L
private const val CHANGE_BUFFER = 16
private const val OTHER_DEVICE = "outro aparelho"
private const val CODE_GROUP = 4
private const val CODE_LENGTH = 12

/** How often the network is searched while some paired device is not visible. */
internal const val SEARCH_EVERY_MS = 60_000L

/**
 * Synchronization as the app uses it: turning it on and off, pairing and exchanging. Every workspace, the planning,
 * the collections and the catalog of books go to every paired device. The port is open (and the device announced)
 * only while it is on.
 */
@Suppress("TooManyFunctions")
class SyncEngine(
    private val identity: Identity,
    private val state: SyncState,
    kept: HistoryStore,
    private val snapshots: SnapshotStore,
    private val catalog: WorkspaceCatalog,
    planning: PlanningLog,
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
    /** What this device writes in the databases that are exchanged; it makes the exchange live. */
    private val writes: Flow<WriteSignal> = emptyFlow(),
    /** The collections of workspaces, which go to every paired device like the planning. */
    collections: CollectionsLog = NoCollections,
    /** The original files of the materials, whose hash and size the rows carry. */
    originalFiles: OriginalFiles = NoOriginalFiles,
    /** A file larger than this comes only when the person asks for it. */
    autoFileLimit: Long = AUTO_FILE_LIMIT_BYTES,
    /** What fetching an original must leave free on the disk. */
    freeReserve: Long = FREE_RESERVE_BYTES,
    /** The port the devices listen on when it is free, tried when the stored one does not answer. */
    private val defaultPort: Int? = null,
    /** The catalog of books, whose rows go to every paired device and whose files come when asked for. */
    acervo: AcervoLog = NoAcervoLog,
) : SyncApi {
    private val shared = SharedDatabases(planning, collections, acervo)
    private val gate = Mutex()
    private val links = LocalLinks(state, snapshots, catalog, ids, nowMs)
    private val originals = Originals(catalog, originalFiles)
    private val originalSync =
        OriginalSync(catalog, originalFiles, FileTransfers(scope, autoFileLimit, freeReserve), ::readFile)
    private val bookSync = AcervoSync(
        acervo,
        originalSync.transfers,
        { deviceId, hash, from, sink -> readFile(deviceId, ACERVO_SYNC_ID, hash, from, sink) },
        { changes.tryEmit(DataChanged(ACERVO_SYNC_ID, null, setOf("book"), null)) },
    )
    private val comparisons = Channel<List<String>>(Channel.CONFLATED)
    private var comparing: Job? = null
    private val bookWrites = Channel<Unit>(Channel.CONFLATED)
    private var comparingBooks: Job? = null
    private val finder = PeerFinder(discovery, defaultPort)
    private val seen = finder.seen
    private var searching: Job? = null
    private val nearby = mutableMapOf<String, DiscoveredPeer>()
    private val lastAuto = mutableMapOf<String, Long>()
    private val mutableStatus =
        MutableStateFlow(SyncStatus(false, identity.name, null, emptyList(), emptyList(), null))
    private val changes = MutableSharedFlow<DataChanged>(extraBufferCapacity = CHANGE_BUFFER)
    private var port: Int? = null
    private var watching: Job? = null
    private var last: LastExchange? = null

    @Volatile
    private var exchanging = false
    private val history = ExchangeHistory(kept, ids, nowMs)
    private val cleanup = Cleanup(state, catalog)
    private val deletions = DeletionNotes(history) { changes.tryEmit(it) }
    private val runner =
        SyncRunner(snapshots, catalog, shared, links, connector, nowMs, { port }, history, cleanup, deletions) {
            changes.tryEmit(it)
        }
    private val host = SyncHost(
        identity,
        state,
        snapshots,
        links,
        catalog,
        shared,
        nowMs,
        window,
        proofs,
        appVersion,
        ::pullRequested,
        { scope.launch { refresh() } },
        history,
        cleanup,
        deletions,
        { deviceId, syncId, log -> runner.peerLogs[deviceId to syncId] = log },
        originalFiles,
        ::contacted,
    )

    private val live = LiveSync(scope, state, LiveNotices(), onStatus = { scope.launch { refresh() } })

    override val status: StateFlow<SyncStatus> = mutableStatus

    override val dataChanged: Flow<DataChanged> = changes.asSharedFlow()

    override val files: StateFlow<FilesStatus> = originalSync.status

    init {
        acervo.named(identity.name)
    }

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
            watching = scope.launch { writes.collect { wrote(it) } }
            comparing = scope.launch { for (preferred in comparisons) compareOriginals(preferred) }
            comparingBooks = scope.launch { for (written in bookWrites) compareBooks(emptyList()) }
            searching = scope.launch { searchForMissing() }
        }
        // Notes the workspaces that are here now, so one deleted before the next exchange is known as deleted.
        val known = links.known()
        refresh()
        scope.launch {
            known.forEach { fillOriginals(it) }
            comparisons.trySend(emptyList())
        }
        if (!state.paused()) originalSync.transfers.resume()
    }

    /**
     * Sets the queue of files from what the workspaces and the catalog of books lack, fetching first from the devices
     * in [preferred] (the ones just exchanged with), then from the paired devices around, then from the others.
     */
    private suspend fun compareOriginals(preferred: List<String>) {
        val ordered = filePeers(preferred)
        try {
            originalSync.reconcile(links.known(), ordered)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            // The workspaces could not be listed now: the next exchange compares them again.
        }
        compareBooks(preferred)
    }

    private suspend fun compareBooks(preferred: List<String>) {
        try {
            bookSync.reconcile(filePeers(preferred))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            // The catalog could not be read now: the next exchange or write compares it again.
        }
    }

    private suspend fun filePeers(preferred: List<String>): List<OriginalPeer> = state.paired().sortedBy { device ->
        when (device.deviceId) {
            in preferred -> 0
            in seen -> 1
            else -> 2
        }
    }.map { OriginalPeer(it.deviceId, it.name) }

    /** Reads the file [hash] of [syncId] from the paired device [deviceId], where it was last seen. */
    private suspend fun readFile(deviceId: String, syncId: String, hash: String, from: Long, sink: ByteSink) {
        val device = state.paired().firstOrNull { it.deviceId == deviceId }
            ?: throw SyncException(SyncErrorCode.NOT_PAIRED, "The device is no longer paired.")
        val address = seen[deviceId] ?: device.address
            ?: throw SyncException(SyncErrorCode.SYNC_OFF, "Device not found on the network.")
        connector.connect(address, device.fingerprint).file(syncId, hash, sink, from)
    }

    /** Gives the materials of a workspace the hash of their originals; the paired devices hear of rows that changed. */
    private suspend fun fillOriginals(linked: LinkedWorkspace) {
        val changed = try {
            originals.fill(linked.workspace)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            // A file that cannot be read now is read again on the next write or the next time sync starts.
            0
        }
        if (changed > 0) live.changed(linked.syncId)
    }

    private suspend fun stopListening() {
        watching?.cancel()
        watching = null
        comparing?.cancel()
        comparing = null
        comparingBooks?.cancel()
        comparingBooks = null
        searching?.cancel()
        searching = null
        originalSync.transfers.clear()
        live.stop()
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
        finder.sighted(peer)
        refresh()
        if (state.paused()) return
        live.reappeared(device.deviceId)
        val due = nowMs() - (lastAuto[device.deviceId] ?: Long.MIN_VALUE / 2) >= AUTO_SYNC_GAP_MS
        if (due && (shared.all.any { it.exists() } || links.known().isNotEmpty())) {
            lastAuto[device.deviceId] = nowMs()
            // On its own: a running exchange may be waiting to hear from this same search.
            scope.launch { syncNow(device.deviceId) }
        }
    }

    private suspend fun searchForMissing() {
        while (true) {
            delay(SEARCH_EVERY_MS)
            if (!state.paused() && state.paired().any { it.deviceId !in seen }) discovery.search()
        }
    }

    /**
     * A paired device reached this one, which tells where it is now even when this one cannot find it. An exchange it
     * asked for counts here too.
     */
    private suspend fun contacted(deviceId: String, remoteHost: String, exchange: Boolean) {
        val device = state.paired().firstOrNull { it.deviceId == deviceId } ?: return
        // The request does not say where the device listens: the port last known for it is kept.
        val listening = seen[deviceId]?.port ?: device.address?.port ?: defaultPort
        val address = listening?.let { PeerAddress(remoteHost, it) } ?: device.address
        // A device that was visible elsewhere moved; one that was not stays out of the live notices until found.
        if (address != null && deviceId in seen) seen[deviceId] = address
        val updated = if (exchange) {
            device.copy(address = address, lastSyncAtMs = nowMs(), problem = null)
        } else {
            device.copy(address = address)
        }
        if (updated != device) {
            state.save(updated)
            refresh()
        }
    }

    private fun pullRequested(deviceId: String, address: PeerAddress) {
        seen[deviceId] = address
        scope.launch { if (!state.paused()) syncNow(deviceId) }
    }

    /** Something was written here: the databases it touched are told to the paired devices after a short wait. */
    private suspend fun wrote(signal: WriteSignal) {
        val syncId = when (signal) {
            is WriteSignal.Workspace -> links.known().firstOrNull { it.workspace.folder == signal.folder }
                ?.also { fillOriginals(it) }?.state?.syncId

            WriteSignal.Planning -> PLANNING_SYNC_ID.takeIf { shared.find(PLANNING_SYNC_ID)?.exists() == true }

            WriteSignal.Collections -> COLLECTIONS_SYNC_ID.takeIf { shared.find(COLLECTIONS_SYNC_ID)?.exists() == true }

            WriteSignal.Acervo -> {
                // A book asked for, added or removed here changes what has to be fetched.
                bookWrites.trySend(Unit)
                ACERVO_SYNC_ID.takeIf { shared.books.exists() }
            }
        }
        syncId?.let(live::changed)
    }

    override suspend fun setPaused(on: Boolean) {
        state.setPaused(on)
        if (on) {
            live.stop()
            originalSync.transfers.pause()
        } else if (state.enabled()) {
            originalSync.transfers.resume()
            // Whatever a device told this one meanwhile was ignored: compare with the ones around right away.
            seen.keys.toList().forEach { deviceId -> scope.launch { syncNow(deviceId) } }
            live.resumed()
        }
        refresh()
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
        live.forget(deviceId)
        state.forget(deviceId)
        seen.remove(deviceId)
        // The file arriving from that device stops (what came stays) and goes on from the others.
        originalSync.transfers.pause()
        compareOriginals(emptyList())
        if (port != null && !state.paused()) originalSync.transfers.resume()
        refresh()
    }

    override suspend fun fetchOriginal(workspaceId: Int, materialId: Int) {
        originalSync.transfers.ask(originalKey(workspaceId, materialId))
    }

    override suspend fun syncIdOf(workspaceId: Int): String = links.known().first {
        it.workspace.id == workspaceId
    }.syncId

    override suspend fun syncNow(deviceId: String?): List<DeviceOutcome> = gate.withLock {
        val devices = state.paired().filter { deviceId == null || it.deviceId == deviceId }
        val outcomes = devices.map { exchangeWith(it) }
        noteChanges(outcomes)
        passOn(outcomes)
        val reached = outcomes.filter { it.problem == null }.map { it.deviceId }
        if (reached.isNotEmpty() && port != null) comparisons.trySend(reached)
        refresh()
        outcomes
    }

    private suspend fun exchangeWith(device: PairedDevice): DeviceOutcome {
        var address: PeerAddress? = null
        val outcome = try {
            var hello: Hello? = null
            val reached = finder.reach(device, searching = port != null) {
                hello = connector.connect(it, device.fingerprint).hello()
            }
            address = reached
            whileExchanging { runner.exchange(device, reached, checkNotNull(hello)) }
        } catch (error: SyncException) {
            unexchanged(device, refusalText(error), error.code)
        } catch (error: PeerUnreachableException) {
            unexchanged(device, unreachableText(error.why))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            unexchanged(device, "A conexão com o aparelho foi interrompida. Tente de novo.")
        }
        if (outcome.problem != null) history.failed(Subject(device.deviceId, device.name), unreached(outcome))
        remember(device, address, outcome)
        return outcome
    }

    /** Tells the screens that data is moving while [block] runs; finding the device is not part of it. */
    private suspend fun <T> whileExchanging(block: suspend () -> T): T {
        exchanging = true
        mutableStatus.update { it.copy(exchanging = true) }
        return try {
            block()
        } finally {
            exchanging = false
            mutableStatus.update { it.copy(exchanging = false) }
        }
    }

    private fun unexchanged(device: PairedDevice, problem: String, refusal: SyncErrorCode? = null) =
        DeviceOutcome(device.deviceId, device.name, emptyList(), problem, refusal)

    private fun refusalText(error: SyncException) = when (error.code) {
        SyncErrorCode.NOT_PAIRED ->
            "O outro aparelho não reconhece mais este. Esqueça um no outro e pareie de novo."

        SyncErrorCode.SYNC_OFF -> "A sincronização está desligada no outro aparelho. Ligue-a lá."

        else -> error.message.orEmpty()
    }

    /** Why no workspace was exchanged with a device, in words for the history. */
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

    /** What arrived from one device may have to go on to the others; a device that was exchanged with owes nothing. */
    private suspend fun passOn(outcomes: List<DeviceOutcome>) {
        for (outcome in outcomes) {
            if (outcome.problem == null) live.settled(outcome.deviceId)
            outcome.workspaces.filter { it.action == SyncAction.PULLED }
                .forEach { live.changed(it.syncId, from = outcome.deviceId) }
        }
    }

    private fun noteChanges(outcomes: List<DeviceOutcome>) {
        for (outcome in outcomes) {
            val pulled = outcome.workspaces.filter { it.action == SyncAction.PULLED }.map { it.name }
            if (pulled.isNotEmpty()) last = LastExchange(outcome.name, nowMs(), pulled)
        }
    }

    override suspend fun history(): SyncHistory = history.read()

    override suspend fun lostVersions(workspaceId: Int?): LostList {
        val names = runner.peerLogs.entries.associate { (key, head) ->
            head.writer to (state.paired().firstOrNull { it.deviceId == key.first }?.name ?: OTHER_DEVICE)
        }
        val sources = mutableListOf<LostSource>()
        workspaceId?.let { id ->
            catalog.list().firstOrNull { it.id == id }?.let { workspace ->
                val syncId = snapshots.stateOf(workspace.folder).syncId ?: workspace.folder
                sources += LostSource(syncId, workspace.name) { catalog.exchanging(workspace, it) }
            }
        }
        shared.all.filter { it.exists() }.forEach { target ->
            sources += LostSource(target.syncId, target.name) { target.exchanging(it) }
        }
        val versions = sources.flatMap { source ->
            try {
                source.read { log ->
                    lostVersionsOf(log.lost(), source.syncId, source.place, log.head().writer) {
                        names[it]
                            ?: OTHER_DEVICE
                    }
                }
            } catch (@Suppress("SwallowedException") error: SyncException) {
                emptyList()
            }
        }.sortedByDescending { it.replacedAtMs }
        return LostList(nowMs(), versions)
    }

    override suspend fun restoreVersion(workspaceId: Int?, version: LostVersion): Restoration {
        val workspace = workspaceId?.let { id -> catalog.list().firstOrNull { it.id == id } }
        val onWorkspace = workspace != null && snapshots.stateOf(workspace.folder).syncId.let { it == version.syncId }
        val target = shared.find(version.syncId)
        val result = when {
            onWorkspace -> catalog.exchanging(checkNotNull(workspace)) {
                it.restore(version.entity, version.uid, version.replacedAtMs)
            }

            target != null -> target.exchanging { it.restore(version.entity, version.uid, version.replacedAtMs) }

            else -> Restoration.Refused(RestoreRefusal.GONE)
        }
        if (result == Restoration.Done) {
            changes.tryEmit(
                DataChanged(version.syncId, if (onWorkspace) workspaceId else null, setOf(version.entity), null),
            )
            live.changed(version.syncId)
        }
        return result
    }

    /** One database whose lost versions are listed, and how to run something over its log. */
    private class LostSource(
        val syncId: String,
        val place: String,
        val read: suspend ((ChangeLog) -> List<LostVersion>) -> List<LostVersion>,
    )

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
        val devices = state.paired().map { device ->
            val online = device.deviceId in seen
            val address = seen[device.deviceId] ?: device.address
            DeviceView(device.deviceId, device.name, online, device.lastSyncAtMs, device.problem, address)
        }
        val paired = state.paired().map { it.deviceId }.toSet()
        val around = nearby.values.filter {
            it.deviceId !in paired
        }.map { NearbyView(it.deviceId, it.name, it.address) }
        val liveState = when {
            !state.enabled() -> LiveState.OFF
            state.paused() -> LiveState.PAUSED
            devices.none { it.online } -> LiveState.NO_PEER
            devices.any { it.problem != null || it.deviceId in live.failing() } -> LiveState.FAILING
            else -> LiveState.LIVE
        }
        val own = port?.let { listening -> localHost()?.let { PeerAddress(it, listening) } }
        mutableStatus.value =
            SyncStatus(state.enabled(), identity.name, port, devices, around, last, liveState, own, exchanging)
    }

    /** What [LiveSync] needs to know and do about the paired devices. */
    private inner class LiveNotices : LivePeers {
        override fun visible(deviceId: String) = seen[deviceId]

        override suspend fun wants(device: PairedDevice, syncId: String) = shared.find(syncId)?.exists()
            ?: links.known().any { it.syncId == syncId }

        override suspend fun pending(device: PairedDevice, syncId: String): Boolean {
            val head = runner.peerLogs[device.deviceId to syncId] ?: return true
            val target = shared.find(syncId)
                ?: WorkspaceTarget(snapshots, catalog, links.find(syncId).workspace, syncId)
            return target.exchanging { it.pending(head) }
        }

        override suspend fun notice(device: PairedDevice, address: PeerAddress, syncId: String) {
            val listening = port ?: return
            connector.connect(address, device.fingerprint).requestPull(syncId, listening)
        }

        override suspend fun everything() = shared.all.map { it.syncId } + links.known().mapNotNull { it.state.syncId }
    }
}
