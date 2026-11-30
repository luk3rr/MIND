/*
 * Filename: SyncFakes.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.IdSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** One workspace of a fake device: what the app would hold, reduced to a text and the vector. */
class FakeWorkspace(var syncId: String?, var vector: VersionVector, var content: String)

class FakeIncoming : Incoming {
    val bytes = mutableListOf<Byte>()

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        for (i in offset until offset + length) this.bytes += bytes[i]
    }

    override fun close() = Unit
}

/** Snapshots over texts in memory; a snapshot is the content of the workspace at the moment it was made. */
class FakeSnapshots(private val deviceId: String) : SnapshotStore {
    val workspaces = mutableMapOf<String, FakeWorkspace>()
    val backups = mutableListOf<String>()
    private val held = mutableMapOf<String, SnapshotManifest>()
    private val contents = mutableMapOf<String, String>()
    var applyFailure: SyncException? = null

    /** What the app does when it writes: the content changes and this device's counter goes up. */
    fun write(folder: String, text: String) {
        val workspace = workspaces.getValue(folder)
        workspace.content = text
        if (workspace.syncId != null) workspace.vector = workspace.vector.bump(deviceId)
    }

    override suspend fun stateOf(folder: String): LocalSyncState {
        val workspace = workspaces.getValue(folder)
        return LocalSyncState(workspace.syncId, workspace.vector, "0008", SyncSummary(workspace.content.length, 0, 1))
    }

    override suspend fun enable(folder: String, syncId: String, deviceId: String) {
        val workspace = workspaces.getValue(folder)
        if (workspace.syncId == null) workspace.syncId = syncId
        workspace.vector = workspace.vector.bump(deviceId)
    }

    override suspend fun keepLocal(folder: String, remote: VersionVector, deviceId: String) {
        val workspace = workspaces.getValue(folder)
        workspace.vector = workspace.vector.merge(remote).bump(deviceId)
    }

    override suspend fun create(folder: String, name: String): SnapshotManifest {
        val workspace = workspaces.getValue(folder)
        val id = "snapshot-${held.size + 1}"
        val manifest = SnapshotManifest(
            id,
            checkNotNull(workspace.syncId),
            name,
            "0008",
            workspace.vector,
            workspace.content.length.toLong(),
            "0".repeat(64),
            emptyList(),
        )
        held[id] = manifest
        contents[id] = workspace.content
        return manifest
    }

    override suspend fun readSnapshot(snapshotId: String, sink: ByteSink) {
        val bytes = contents[snapshotId]?.encodeToByteArray()
            ?: throw SyncException(SyncErrorCode.SNAPSHOT_GONE, "gone")
        sink.write(bytes, 0, bytes.size)
    }

    override suspend fun readFile(folder: String, hash: String, sink: ByteSink) = Unit

    override suspend fun missingFiles(folder: String, manifest: SnapshotManifest) = emptyList<ManifestFile>()

    override suspend fun openIncoming(folder: String): Incoming = FakeIncoming()

    override suspend fun storeFile(folder: String, file: ManifestFile, incoming: Incoming) = Unit

    override suspend fun apply(folder: String, manifest: SnapshotManifest, incoming: Incoming): AppliedSnapshot {
        applyFailure?.let { throw it }
        val workspace = workspaces.getValue(folder)
        backups += workspace.content
        workspace.content = (incoming as FakeIncoming).bytes.toByteArray().decodeToString()
        workspace.syncId = manifest.syncId
        workspace.vector = manifest.vector
        return AppliedSnapshot("backup-${backups.size}")
    }
}

class FakeCatalog(private val snapshots: FakeSnapshots) : WorkspaceCatalog {
    private val all = mutableListOf<LocalWorkspace>()
    val closedFolders = mutableListOf<String>()

    fun add(name: String, content: String = ""): LocalWorkspace {
        val workspace = LocalWorkspace(all.size + 1, name, "folder-${all.size + 1}")
        all += workspace
        snapshots.workspaces[workspace.folder] = FakeWorkspace(null, VersionVector(), content)
        return workspace
    }

    override suspend fun list() = all.toList()

    override suspend fun create(name: String) = add(name)

    override suspend fun <T> closed(workspace: LocalWorkspace, block: suspend () -> T): T {
        closedFolders += workspace.folder
        return block()
    }
}

class MemoryState : SyncState {
    private var on = false
    private val devices = mutableMapOf<String, PairedDevice>()
    private val links = mutableSetOf<Pair<String, String>>()
    private val pending = mutableListOf<PendingConflict>()

    override suspend fun enabled() = on

    override suspend fun setEnabled(on: Boolean) {
        this.on = on
    }

    override suspend fun paired() = devices.values.toList()

    override suspend fun save(device: PairedDevice) {
        devices[device.deviceId] = device
    }

    override suspend fun forget(deviceId: String) {
        devices.remove(deviceId)
        links.removeAll { it.first == deviceId }
    }

    override suspend fun isLinked(deviceId: String, syncId: String) = deviceId to syncId in links

    override suspend fun setLinked(deviceId: String, syncId: String, linked: Boolean) {
        if (linked) links += deviceId to syncId else links -= deviceId to syncId
    }

    override suspend fun conflicts() = pending.toList()

    override suspend fun saveConflict(conflict: PendingConflict) {
        pending.removeAll { it.deviceId == conflict.deviceId && it.syncId == conflict.syncId }
        pending += conflict
    }

    override suspend fun clearConflict(deviceId: String, syncId: String) {
        pending.removeAll { it.deviceId == deviceId && it.syncId == syncId }
    }
}

/** The "network" of the tests: the handlers of every running server, by address. */
class World {
    val servers = mutableMapOf<PeerAddress, Pair<SyncHandlers, String>>()
    var nowMs = 1_000_000L
    var unreachable = false

    /** The fingerprint a device in the middle would show to whoever connects without a pinned one. */
    var impostor: String? = null
}

/** A stand-in for the HMAC: it joins what the proof is bound to, so a different binding gives a different proof. */
object FakeProofs : PairingProofs {
    override fun proof(secret: String, serverFingerprint: String, clientFingerprint: String, role: String) =
        "$role|$secret|$serverFingerprint|$clientFingerprint"
}

class FakeIdentity(override val deviceId: String, override val name: String, override val fingerprint: String) :
    Identity

class FakeServer(
    private val world: World,
    private val host: String,
    private val port: Int,
    private val fingerprint: String,
) : SyncServer {
    var running = false
        private set

    override suspend fun start(handlers: SyncHandlers): Int {
        running = true
        world.servers[PeerAddress(host, port)] = handlers to fingerprint
        return port
    }

    override fun stop() {
        running = false
        world.servers.remove(PeerAddress(host, port))
    }
}

class FakeDiscovery : Discovery {
    val flow = MutableSharedFlow<DiscoveredPeer>(extraBufferCapacity = 8)
    var announced: Int? = null

    override fun announce(port: Int, deviceId: String, name: String) {
        announced = port
    }

    override fun stopAnnounce() {
        announced = null
    }

    override fun find(): Flow<DiscoveredPeer> = flow.asSharedFlow()
}

/** A client that calls the handlers of another fake device directly, as the server would after the handshake. */
private class LoopClient(
    private val handlers: SyncHandlers,
    private val caller: String,
    private val callerHost: String,
    private val serverFingerprint: String,
) : PeerClient {
    override suspend fun hello() = handlers.hello(caller)

    override suspend fun pair(build: (String) -> PairRequest) = handlers.pair(build(serverFingerprint), callerHost)

    override suspend fun workspaces() = handlers.workspaces(caller)

    override suspend fun createSnapshot(syncId: String) = handlers.createSnapshot(caller, syncId)

    override suspend fun download(snapshotId: String, sink: ByteSink) = handlers.download(caller, snapshotId, sink)

    override suspend fun file(syncId: String, hash: String, sink: ByteSink) = handlers.file(caller, syncId, hash, sink)

    override suspend fun requestPull(syncId: String, vector: VersionVector, port: Int) =
        handlers.pullRequested(caller, syncId, PullRequest(vector, port), callerHost)
}

/** One fake device with everything the engine needs. */
class Node(val name: String, val world: World, scope: CoroutineScope, index: Int, ids: IdSource) {
    val id = "dev-$name"
    val fingerprint = name.repeat(64).take(64)
    val host = "10.0.0.$index"
    val snapshots = FakeSnapshots(id)
    val catalog = FakeCatalog(snapshots)
    val state = MemoryState()
    val discovery = FakeDiscovery()
    val server = FakeServer(world, host, 4000 + index, fingerprint)
    private var secrets = 0
    val engine = SyncEngine(
        identity = FakeIdentity(id, "Device $name", fingerprint),
        state = state,
        snapshots = snapshots,
        catalog = catalog,
        connector = { address, expected ->
            val target = world.servers[address]
            val wrongCertificate = target != null && expected != null && target.second != expected
            if (world.unreachable || target == null || wrongCertificate) {
                throw IllegalStateException("cannot connect to $address")
            }
            // a device in the middle shows another certificate: the proof then cannot match
            LoopClient(target.first, id, host, world.impostor ?: target.second)
        },
        server = server,
        discovery = discovery,
        window = PairingWindow({ world.nowMs }, { "SECRET${name.uppercase()}${++secrets}ABCDEFGH".take(12) }),
        proofs = FakeProofs,
        ids = ids,
        scope = scope,
        nowMs = { world.nowMs },
        appVersion = "test",
        localHost = { host },
    )
}
