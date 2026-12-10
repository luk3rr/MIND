/*
 * Filename: SyncHost.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** The server side of the exchange: what this device answers to the devices it paired with. */
@Suppress("TooManyFunctions") // one function per route of the protocol, and what they share
internal class SyncHost(
    private val identity: Identity,
    private val state: SyncState,
    private val snapshots: SnapshotStore,
    private val links: LocalLinks,
    private val catalog: WorkspaceCatalog,
    private val shared: SharedDatabases,
    private val nowMs: () -> Long,
    private val window: PairingWindow,
    private val proofs: PairingProofs,
    private val appVersion: String,
    /** Called when a device asks this one to fetch its data; [PeerAddress] is where that device listens. */
    private val onPullRequested: (deviceId: String, PeerAddress) -> Unit,
    private val onPaired: () -> Unit,
    private val history: ExchangeHistory,
    private val cleanup: Cleanup,
    private val deletions: DeletionNotes,
    /** Called with the log a device showed when it asked for changes, so the live notices know what it has. */
    private val heard: (deviceId: String, syncId: String, LogHead) -> Unit = { _, _, _ -> },
    private val originals: OriginalFiles = NoOriginalFiles,
    private val onContact: suspend (deviceId: String, remoteHost: String, exchange: Boolean) -> Unit = { _, _, _ -> },
) : SyncHandlers {
    private suspend fun subject(caller: String, target: ExchangeTarget) = Subject(
        caller,
        state.paired().firstOrNull { it.deviceId == caller }?.name ?: caller,
        target.syncId,
        target.name,
    )

    /** What the device [caller] reads and confirms under [syncId]. */
    private suspend fun served(syncId: String): ExchangeTarget =
        shared.find(syncId) ?: WorkspaceTarget(snapshots, catalog, links.find(syncId).workspace, syncId)

    /** The shared databases as they are listed; left out while there is none or it cannot be written. */
    private suspend fun sharedEntries(): List<WorkspaceEntry> = shared.all.mapNotNull { target ->
        if (target.exists()) {
            try {
                val head = target.exchanging { it.head() }
                WorkspaceEntry(target.syncId, target.name, target.revision(), head)
            } catch (@Suppress("SwallowedException") error: SyncException) {
                null
            }
        } else {
            null
        }
    }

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

    override suspend fun contacted(caller: String, remoteHost: String, exchange: Boolean) =
        onContact(caller, remoteHost, exchange)

    override suspend fun hello(caller: String) =
        Hello(SYNC_PROTOCOL, identity.deviceId, identity.name, appVersion, nowMs())

    override suspend fun workspaces(caller: String): List<WorkspaceEntry> = links.known().map {
        val head = catalog.exchanging(it.workspace) { log -> log.head() }
        WorkspaceEntry(it.syncId, it.workspace.name, it.state.schemaRevision, head, it.sinceMs)
    } + sharedEntries()

    override suspend fun deletions(caller: String, theirs: Deletions): Deletions {
        val name = state.paired().firstOrNull { it.deviceId == caller }?.name ?: caller
        deletions.told(caller, name, links.deleteAsThey(theirs.deleted))
        return Deletions(links.deletedHere())
    }

    override suspend fun changes(caller: String, syncId: String, request: ChangesRequest): ChangeBatch {
        requireSameClock(request.nowMs, nowMs())
        val target = served(syncId)
        heard(caller, syncId, request.reader)
        val batch = target.exchanging { log ->
            log.repairClock()
            // Who asks for what came after a position has everything up to it.
            request.since?.let { log.noteSeen(request.reader.logId, it) }
            log.export(request.since, request.reader.writer)
        }
        history.sent(subject(caller, target), itemsSent(batch), wholeCopy = request.since == null)
        return batch
    }

    override suspend fun result(caller: String, syncId: String, result: ExchangeResult) {
        val target = served(syncId)
        if (result.applied) {
            target.exchanging { it.noteSeen(result.logId, result.upTo) }
            if (target is WorkspaceTarget) cleanup.after(caller, target.workspace, syncId, result.logId)
        }
        history.confirmed(caller, syncId, result)
    }

    override suspend fun createSnapshot(caller: String, syncId: String, request: SnapshotRequest): SnapshotManifest {
        requireSameClock(request.nowMs, nowMs())
        val linked = links.find(syncId)
        catalog.exchanging(linked.workspace) {
            it.repairClock()
            it.head()
        }
        val manifest = snapshots.create(linked.workspace.folder, linked.workspace.name)
        val target = WorkspaceTarget(snapshots, catalog, linked.workspace, syncId)
        history.sent(subject(caller, target), ExchangeItems(), wholeCopy = true)
        return manifest
    }

    override suspend fun download(caller: String, snapshotId: String, sink: ByteSink) =
        snapshots.readSnapshot(snapshotId, sink)

    /**
     * The original of a live material with that hash, when the file here is known to be that version (its hash was
     * computed or checked here and it did not change since), else a picture.
     */
    override suspend fun file(caller: String, syncId: String, hash: String, sink: ByteSink, from: Long) {
        if (syncId == ACERVO_SYNC_ID) return shared.books.serve(hash, from, sink)
        val workspace = links.known().firstOrNull { it.syncId == syncId }?.workspace
            ?: throw SyncException(SyncErrorCode.FILE_MISSING, "This workspace is not on this device.")
        val (row, cache) = catalog.exchanging(workspace) { log ->
            log.originals().firstOrNull { !it.deleted && it.sha256 == hash } to log.cachedOriginals()
        }
        if (row != null) {
            val stat = originals.stat(workspace.folder, row.storedPath)
            val known = cache[row.storedPath]
            val same = stat != null && known != null && known.sha256 == hash && known.size == stat.size &&
                known.modifiedMs == stat.modifiedMs
            if (same) return originals.read(workspace.folder, row.storedPath, from, sink)
        }
        snapshots.readFile(workspace.folder, hash, sink, from)
    }

    // Every workspace goes to every paired device, so the request may name one this device does not have yet.
    override suspend fun pullRequested(caller: String, syncId: String, request: PullRequest, remoteHost: String) {
        if (request.port > 0) onPullRequested(caller, PeerAddress(remoteHost, request.port))
    }
}
