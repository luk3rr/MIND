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
    private val window: PairingWindow,
    private val proofs: PairingProofs,
    private val appVersion: String,
    /** Called when a device asks this one to fetch its data; [PeerAddress] is where that device listens. */
    private val onPullRequested: (deviceId: String, PeerAddress) -> Unit,
    private val onPaired: () -> Unit,
) : SyncHandlers {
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

    override suspend fun hello(caller: String) = Hello(SYNC_PROTOCOL, identity.deviceId, identity.name, appVersion)

    override suspend fun workspaces(caller: String): List<WorkspaceEntry> = links.linkedTo(caller).map {
        WorkspaceEntry(
            checkNotNull(it.state.syncId),
            it.workspace.name,
            it.state.schemaRevision,
            it.state.vector,
            it.state.summary,
        )
    }

    override suspend fun createSnapshot(caller: String, syncId: String): SnapshotManifest {
        val linked = links.find(caller, syncId)
        return snapshots.create(linked.workspace.folder, linked.workspace.name)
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
