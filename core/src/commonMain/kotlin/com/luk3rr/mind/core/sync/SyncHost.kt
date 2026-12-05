/*
 * Filename: SyncHost.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** The server side of the exchange: what this device answers to the devices it paired with. */
internal class SyncHost(
    private val identity: Identity,
    private val state: SyncState,
    private val snapshots: SnapshotStore,
    private val links: LocalLinks,
    private val catalog: WorkspaceCatalog,
    private val nowMs: () -> Long,
    private val window: PairingWindow,
    private val proofs: PairingProofs,
    private val appVersion: String,
    /** Called when a device asks this one to fetch its data; [PeerAddress] is where that device listens. */
    private val onPullRequested: (deviceId: String, PeerAddress) -> Unit,
    private val onPaired: () -> Unit,
    private val history: ExchangeHistory,
    private val cleanup: Cleanup,
) : SyncHandlers {
    private suspend fun subject(caller: String, linked: LinkedWorkspace) = Subject(
        caller,
        state.paired().firstOrNull { it.deviceId == caller }?.name ?: caller,
        linked.state.syncId,
        linked.workspace.name,
    )

    override suspend fun pair(request: PairRequest, remoteHost: String): PairReply {
        val secret = window.accept { given ->
            sameText(request.proof, proofs.proof(given, identity.fingerprint, request.certFingerprint, PROOF_CLIENT))
        } ?: throw SyncException(SyncErrorCode.PAIR_REFUSED, "The pairing code is wrong or has expired.")
        val address = request.port?.let { PeerAddress(remoteHost, it) }
        state.save(PairedDevice(request.deviceId, request.name, request.certFingerprint, address))
        onPaired()
        val proof = proofs.proof(secret, identity.fingerprint, request.certFingerprint, PROOF_SERVER)
        return PairReply(identity.deviceId, identity.name, proof)
    }

    override suspend fun hello(caller: String) =
        Hello(SYNC_PROTOCOL, identity.deviceId, identity.name, appVersion, nowMs())

    override suspend fun workspaces(caller: String): List<WorkspaceEntry> = links.linkedTo(caller).map {
        val head = catalog.exchanging(it.workspace) { log -> log.head() }
        val state = snapshots.stateOf(it.workspace.folder)
        WorkspaceEntry(checkNotNull(state.syncId), it.workspace.name, state.schemaRevision, head)
    }

    override suspend fun changes(caller: String, syncId: String, request: ChangesRequest): ChangeBatch {
        requireSameClock(request.nowMs, nowMs())
        val linked = links.find(caller, syncId)
        val batch = catalog.exchanging(linked.workspace) { log ->
            log.repairClock()
            // Who asks for what came after a position has everything up to it.
            log.noteSeen(request.reader.logId, request.since)
            log.export(request.since, request.reader.writer)
        }
        history.sent(subject(caller, linked), itemsSent(batch))
        return batch
    }

    override suspend fun result(caller: String, syncId: String, result: ExchangeResult) {
        val workspace = links.find(caller, syncId).workspace
        if (result.applied) {
            catalog.exchanging(workspace) { it.noteSeen(result.logId, result.upTo) }
            cleanup.after(caller, workspace, syncId, result.logId)
        }
        history.confirmed(caller, syncId, result)
    }

    override suspend fun createSnapshot(caller: String, syncId: String, request: SnapshotRequest): SnapshotManifest {
        requireSameClock(request.nowMs, nowMs())
        val linked = links.find(caller, syncId)
        catalog.exchanging(linked.workspace) {
            it.repairClock()
            it.head()
        }
        val manifest = snapshots.create(linked.workspace.folder, linked.workspace.name)
        history.sent(subject(caller, linked), ExchangeItems(), wholeCopy = true)
        return manifest
    }

    override suspend fun download(caller: String, snapshotId: String, sink: ByteSink) =
        snapshots.readSnapshot(snapshotId, sink)

    override suspend fun file(caller: String, syncId: String, hash: String, sink: ByteSink) =
        snapshots.readFile(links.find(caller, syncId).workspace.folder, hash, sink)

    override suspend fun pullRequested(caller: String, syncId: String, request: PullRequest, remoteHost: String) {
        links.find(caller, syncId)
        if (request.port > 0) onPullRequested(caller, PeerAddress(remoteHost, request.port))
    }
}
