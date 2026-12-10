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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val FORMAT = "0012"
private const val ENTITY = "item"
private const val TEXT = "text"

/**
 * A log of changes reduced to texts by key, where the later write wins: enough for the engine, which only moves
 * batches and cursors around. The real merge is proved over real databases.
 */
class FakeLog(private val writer: String, private val clock: () -> Long, born: LogPosition? = null) : ChangeLog {
    private class Row(val seq: Long, val change: RowChange)

    private val id = "log-${++made}"
    private val origin = born
    private val rows = mutableMapOf<String, Row>()
    private val received = mutableMapOf<String, Long>()
    private val seen = mutableMapOf<String, Long>()
    private var lastSeq = born?.seq ?: 0
    var failure: SyncException? = null
    var incomplete = false
    var repairs = true

    fun write(key: String, text: String) {
        val values = JsonObject(mapOf(TEXT to JsonPrimitive(text)))
        put(RowChange(ENTITY, key, clock(), writer, values))
    }

    fun content(): Map<String, String> =
        rows.mapValues { (_, row) -> (row.change.values.getValue(TEXT) as JsonPrimitive).content }

    fun stamps(): List<Long> = rows.values.map { it.change.stamp }

    private fun put(change: RowChange) {
        rows[change.uid] = Row(++lastSeq, change)
    }

    /** Takes the rows of a whole copy of the log at [source], as they were there. */
    fun copyOf(source: ChangeBatch) {
        source.changes.forEachIndexed { index, change -> rows[change.uid] = Row(index + 1L, change) }
        received[source.logId] = source.upTo
        seen[source.logId] = source.upTo
    }

    override fun head() = LogHead(id, writer, lastSeq, origin)

    override fun resume(peer: LogHead): Long? {
        val born = peer.born?.takeIf { it.logId == id }?.seq
        return received[peer.logId] ?: born?.also {
            received[peer.logId] = it
            seen[peer.logId] = maxOf(it, seen[peer.logId] ?: 0)
        }
    }

    override fun export(since: Long?, peerWriter: String): ChangeBatch {
        val wanted = rows.values.filter { since == null || (it.seq > since && it.change.device != peerWriter) }
        return ChangeBatch(id, since, lastSeq, wanted.sortedBy { it.seq }.map { it.change })
    }

    override fun merge(batch: ChangeBatch): Merged {
        failure?.let { throw it }
        if (incomplete) return Merged.Waiting(1)
        val applied = batch.changes.filter { change ->
            val here = rows[change.uid]?.change
            here == null || here.stamp < change.stamp
        }
        applied.forEach(::put)
        received[batch.logId] = batch.upTo
        return Merged.Whole(applied.map { Applied(it, Effect.CHANGED) }, 0)
    }

    override fun noteSeen(peerLog: String, upTo: Long) {
        seen[peerLog] = maxOf(upTo, seen[peerLog] ?: 0)
    }

    /** The logs each request to empty deleted text named. */
    val emptied = mutableListOf<List<String>>()

    override fun empty(peerLogs: List<String>) {
        emptied += peerLogs
    }

    override fun pending(peer: LogHead) = export(seen[peer.logId] ?: 0, peer.writer).changes.isNotEmpty()

    /** The versions that lost, as [lost] lists them. */
    val lostRows = mutableListOf<LostRow>()

    override fun lost(limit: Int): List<LostRow> = lostRows.take(limit)

    override fun restore(entity: String, uid: String, replacedAtMs: Long): Restoration {
        val row = lostRows.firstOrNull { it.version.uid == uid && it.replacedAtMs == replacedAtMs }
            ?: return Restoration.Refused(RestoreRefusal.GONE)
        lostRows -= row
        put(row.version.copy(stamp = clock(), device = writer))
        return Restoration.Done
    }

    override fun repairClock() {
        if (!repairs) return
        val now = clock()
        rows.replaceAll { _, row ->
            val change = row.change
            if (change.stamp > now + CLOCK_TOLERANCE_MS) Row(row.seq, change.copy(stamp = now)) else row
        }
    }

    private companion object {
        var made = 0
    }
}

class FakeWorkspace(var syncId: String?, var log: FakeLog, var format: String = FORMAT)

class FakeIncoming : Incoming {
    val bytes = mutableListOf<Byte>()

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        for (i in offset until offset + length) this.bytes += bytes[i]
    }

    override fun close() = Unit

    fun batch() = SyncJson.decodeFromString(ChangeBatch.serializer(), bytes.toByteArray().decodeToString())
}

/** Snapshots over the logs in memory; a snapshot is the whole content at the moment it was made. */
class FakeSnapshots(private val writer: String, private val clock: () -> Long) : SnapshotStore {
    val workspaces = mutableMapOf<String, FakeWorkspace>()
    private val contents = mutableListOf<String>()
    var applyFailure: SyncException? = null

    /** How many whole copies were made to be sent. */
    val sent get() = contents.size

    override suspend fun stateOf(folder: String) =
        workspaces.getValue(folder).let { LocalSyncState(it.syncId, it.format) }

    override suspend fun enable(folder: String, syncId: String) {
        val workspace = workspaces.getValue(folder)
        if (workspace.syncId == null) workspace.syncId = syncId
    }

    override suspend fun create(folder: String, name: String): SnapshotManifest {
        val workspace = workspaces.getValue(folder)
        val text = SyncJson.encodeToString(ChangeBatch.serializer(), workspace.log.export(null, ""))
        contents += text
        return SnapshotManifest(
            "${contents.size - 1}",
            checkNotNull(workspace.syncId),
            name,
            workspace.format,
            writer,
            text.length.toLong(),
            "0".repeat(64),
            emptyList(),
        )
    }

    override suspend fun readSnapshot(snapshotId: String, sink: ByteSink) {
        val bytes = contents.getOrNull(snapshotId.toInt())?.encodeToByteArray()
            ?: throw SyncException(SyncErrorCode.SNAPSHOT_GONE, "gone")
        sink.write(bytes, 0, bytes.size)
    }

    override suspend fun readFile(folder: String, hash: String, sink: ByteSink, from: Long) = Unit

    override suspend fun missingFiles(folder: String, files: List<ManifestFile>) = emptyList<ManifestFile>()

    override suspend fun openIncoming(folder: String): Incoming = FakeIncoming()

    override suspend fun storeFile(folder: String, file: ManifestFile, incoming: Incoming) = Unit

    override suspend fun contentOf(manifest: SnapshotManifest, incoming: Incoming, readerWriter: String) =
        (incoming as FakeIncoming).batch()

    override suspend fun apply(folder: String, manifest: SnapshotManifest, incoming: Incoming): AppliedSnapshot {
        applyFailure?.let { throw it }
        val batch = (incoming as FakeIncoming).batch()
        val workspace = workspaces.getValue(folder)
        workspace.syncId = manifest.syncId
        workspace.log = FakeLog(writer, clock, LogPosition(batch.logId, batch.upTo)).also { it.copyOf(batch) }
        return AppliedSnapshot("backup")
    }
}

class FakeCatalog(private val snapshots: FakeSnapshots, private val writer: String, private val clock: () -> Long) :
    WorkspaceCatalog {
    private val all = mutableListOf<LocalWorkspace>()
    private var made = 0
    val closedFolders = mutableListOf<String>()

    /** The workspaces deleted because another device deleted them, by name. */
    val deleted = mutableListOf<String>()

    /** Set to make the backup taken before a deletion fail. */
    var backupFails = false

    fun add(name: String): LocalWorkspace {
        made++
        val workspace = LocalWorkspace(made, name, "folder-$made")
        all += workspace
        snapshots.workspaces[workspace.folder] = FakeWorkspace(null, FakeLog(writer, clock))
        return workspace
    }

    override suspend fun list() = all.toList()

    /** The only workspace of this device. */
    fun only() = all.single()

    override suspend fun create(name: String) = add(name)

    override suspend fun <T> exchanging(workspace: LocalWorkspace, block: (ChangeLog) -> T): T =
        block(snapshots.workspaces.getValue(workspace.folder).log)

    override suspend fun <T> closed(workspace: LocalWorkspace, block: suspend () -> T): T {
        closedFolders += workspace.folder
        return block()
    }

    /** Deletes [workspace] the way the person does, without a backup. */
    fun remove(workspace: LocalWorkspace) {
        all.remove(workspace)
        snapshots.workspaces.remove(workspace.folder)
    }

    override suspend fun delete(workspace: LocalWorkspace): String {
        check(!backupFails) { "the disk is full" }
        remove(workspace)
        deleted += workspace.name
        return "deleted-workspaces/${workspace.name}.zip"
    }
}

/** The planning of a fake device: there is none until something is written or exchanged. */
class FakePlanning(writer: String, clock: () -> Long) : PlanningLog {
    val log = FakeLog(writer, clock)
    private var made = false
    var failure: SyncException? = null
    override var revision = "0002"

    fun write(key: String, text: String) {
        made = true
        log.write(key, text)
    }

    override suspend fun exists() = made

    override suspend fun <T> exchanging(block: (ChangeLog) -> T): T {
        failure?.let { throw it }
        made = true
        return block(log)
    }
}

/** The collections of a fake device: there are none until something is written or exchanged. */
class FakeCollections(writer: String, clock: () -> Long) : CollectionsLog {
    val log = FakeLog(writer, clock)
    private var made = false
    override var revision = "0001"

    fun write(key: String, text: String) {
        made = true
        log.write(key, text)
    }

    override suspend fun exists() = made

    override suspend fun <T> exchanging(block: (ChangeLog) -> T): T {
        made = true
        return block(log)
    }
}

class MemoryState : SyncState {
    private var on = false
    private val devices = mutableMapOf<String, PairedDevice>()
    private var kept = WorkspacePresence()

    override suspend fun enabled() = on

    override suspend fun setEnabled(on: Boolean) {
        this.on = on
    }

    private var pause = false

    override suspend fun paused() = pause

    override suspend fun setPaused(on: Boolean) {
        pause = on
    }

    override suspend fun paired() = devices.values.toList()

    override suspend fun save(device: PairedDevice) {
        devices[device.deviceId] = device
    }

    override suspend fun forget(deviceId: String) {
        devices.remove(deviceId)
    }

    private val logs = mutableMapOf<Pair<String, String>, String>()

    override suspend fun setLog(deviceId: String, syncId: String, logId: String) {
        logs[deviceId to syncId] = logId
    }

    override suspend fun linkedLogs(syncId: String) = paired().map { logs[it.deviceId to syncId] }

    override suspend fun presence() = kept

    override suspend fun savePresence(presence: WorkspacePresence) {
        kept = presence
    }
}

/** The "network" of the tests: the handlers of every running server, by address. */
class World {
    val servers = mutableMapOf<PeerAddress, Pair<SyncHandlers, String>>()
    var nowMs = 1_000_000L
    var unreachable = false

    /** The protocol a device says it speaks, by device id, when it is not the one of this app. */
    val protocols = mutableMapOf<String, Int>()

    /** How many connections were refused because [unreachable] was set. */
    var refused = 0

    /** Every request to fetch something that was made, as `caller -> syncId`. */
    val pulls = mutableListOf<Pair<String, String>>()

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
    private val host: () -> String,
    private val port: Int,
    private val fingerprint: String,
) : SyncServer {
    var running = false
        private set
    private var listening: PeerAddress? = null

    override suspend fun start(handlers: SyncHandlers): Int {
        running = true
        listening = PeerAddress(host(), port)
        world.servers[PeerAddress(host(), port)] = handlers to fingerprint
        return port
    }

    override fun stop() {
        running = false
        world.servers.remove(listening)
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

    /** What answers when the network is searched again; nothing unless a test says so. */
    var onSearch: () -> Unit = {}

    override fun search() = onSearch()

    override fun find(): Flow<DiscoveredPeer> = flow.asSharedFlow()
}

/** A client that calls the handlers of another fake device directly, as the server would after the handshake. */
private class LoopClient(
    private val handlers: SyncHandlers,
    private val caller: String,
    private val callerHost: String,
    private val serverFingerprint: String,
    private val pulls: MutableList<Pair<String, String>>,
    private val protocols: Map<String, Int> = emptyMap(),
) : PeerClient {
    private suspend fun contact(exchange: Boolean) = handlers.contacted(caller, callerHost, exchange)

    override suspend fun hello() = handlers.hello(caller).also { contact(false) }.let { hello ->
        protocols[hello.deviceId]?.let { hello.copy(protocol = it) } ?: hello
    }

    override suspend fun pair(build: (String) -> PairRequest) = handlers.pair(build(serverFingerprint), callerHost)

    override suspend fun workspaces() = handlers.workspaces(caller).also { contact(true) }

    override suspend fun deletions(mine: Deletions) = handlers.deletions(caller, mine)

    override suspend fun changes(syncId: String, request: ChangesRequest) = handlers.changes(caller, syncId, request)

    override suspend fun result(syncId: String, result: ExchangeResult) {
        contact(true)
        handlers.result(caller, syncId, result)
    }

    override suspend fun createSnapshot(syncId: String, request: SnapshotRequest) =
        handlers.createSnapshot(caller, syncId, request)

    override suspend fun download(snapshotId: String, sink: ByteSink) = handlers.download(caller, snapshotId, sink)

    override suspend fun file(syncId: String, hash: String, sink: ByteSink, from: Long) =
        handlers.file(caller, syncId, hash, sink, from)

    override suspend fun requestPull(syncId: String, port: Int) {
        pulls += caller to syncId
        handlers.pullRequested(caller, syncId, PullRequest(port), callerHost)
    }
}

class MemoryHistory : HistoryStore {
    var entries: List<HistoryEntry> = emptyList()
    var broken = false

    override suspend fun read(): List<HistoryEntry> {
        check(!broken) { "cannot read" }
        return entries
    }

    override suspend fun update(change: (List<HistoryEntry>) -> List<HistoryEntry>) {
        check(!broken) { "cannot write" }
        entries = change(entries)
    }
}

/** One fake device with everything the engine needs. */
class Node(val name: String, val world: World, scope: CoroutineScope, index: Int, ids: IdSource) {
    val id = "dev-$name"
    val fingerprint = name.repeat(64).take(64)

    /** Where this device is on the network; it takes effect on the next start of the server. */
    var host = "10.0.0.$index"

    /** How far the clock of this device is from the one of the world. */
    var skewMs = 0L
    private val clock = { world.nowMs + skewMs }
    val snapshots = FakeSnapshots(id, clock)
    val catalog = FakeCatalog(snapshots, id, clock)
    val planning = FakePlanning(id, clock)
    val collections = FakeCollections(id, clock)

    /** Says another protocol version than this app's. */
    var protocol: Int?
        get() = world.protocols[id]
        set(value) {
            if (value == null) world.protocols.remove(id) else world.protocols[id] = value
        }
    val state = MemoryState()
    val history = MemoryHistory()
    val discovery = FakeDiscovery()

    /** What this device writes in its databases, as the stores say it. */
    val writes = MutableSharedFlow<WriteSignal>(extraBufferCapacity = 16)
    val server = FakeServer(world, { host }, 4000 + index, fingerprint)
    private var secrets = 0
    val engine = SyncEngine(
        identity = FakeIdentity(id, "Device $name", fingerprint),
        state = state,
        kept = history,
        snapshots = snapshots,
        catalog = catalog,
        planning = planning,
        collections = collections,
        connector = { address, expected ->
            val target = world.servers[address]
            val wrongCertificate = target != null && expected != null && target.second != expected
            if (world.unreachable || target == null || wrongCertificate) {
                if (world.unreachable) world.refused++
                throw PeerUnreachableException(
                    Unreachable.NO_ANSWER,
                    IllegalStateException("cannot connect to $address"),
                )
            }
            // a device in the middle shows another certificate: the proof then cannot match
            LoopClient(target.first, id, host, world.impostor ?: target.second, world.pulls, world.protocols)
        },
        server = server,
        discovery = discovery,
        window = PairingWindow({ world.nowMs }, { "SECRET${name.uppercase()}${++secrets}ABCDEFGH".take(12) }),
        proofs = FakeProofs,
        ids = ids,
        scope = scope,
        nowMs = clock,
        appVersion = "test",
        localHost = { host },
        writes = writes,
    )
}
