/*
 * Filename: SyncDevice.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicRenameInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.sync.PairingWindow
import com.luk3rr.mind.core.sync.PeerConnector
import com.luk3rr.mind.core.sync.SyncEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import java.io.File

internal const val DEVICE_NOW = 1_773_154_800_000L
internal const val DEVICE_FOLDER = "study"

internal val DEVICE_KNOWN = KnownMigrations(
    app = GeneratedMigrations.app.map { it.id },
    workspace = GeneratedMigrations.workspace.map { it.id },
    planning = GeneratedMigrations.planning.map { it.id },
    acervo = GeneratedMigrations.acervo.map { it.id },
)

/** One device: its own data folder, its own identity, a real TLS server and the engine over them. */
internal class Device(
    val dir: File,
    val name: String,
    private val scope: CoroutineScope,
    /** The folder of books of the device, when the test keeps a catalog on it. */
    bookFiles: com.luk3rr.mind.core.acervo.BookFiles? = null,
) {
    val identity = DeviceIdentity.loadOrCreate(
        dir.path,
        name,
        IdSource {
            java.util.UUID.randomUUID().toString()
        },
    ) { DEVICE_NOW }
    val state = FileSyncState(dir.path)
    private val factory = BundledStoreFactory { DEVICE_NOW }
    val core: CoreApi = DefaultCoreApi(
        factory,
        dir.path,
        DEVICE_KNOWN,
        pdfs = bookFiles?.let { PdfBoxDocuments() },
        bookFiles = bookFiles,
    ) { DEVICE_NOW }
    val snapshots = FileSnapshotStore(dir.path, DEVICE_KNOWN, { DEVICE_NOW })
    val server = TlsSyncServer(identity, { fingerprint ->
        runBlocking { state.paired().firstOrNull { it.fingerprint == fingerprint }?.deviceId }
    })
    val engine = SyncEngine(
        identity = identity,
        state = state,
        kept = FileSyncHistory(dir.path),
        snapshots = snapshots,
        catalog = (core as DefaultCoreApi).syncCatalog,
        planning = core.syncPlanning,
        collections = core.syncCollections,
        originalFiles = FileOriginalFiles(dir.path),
        connector = PeerConnector { address, fingerprint -> TlsPeerClient(identity, address, fingerprint) },
        server = server,
        discovery = object : com.luk3rr.mind.core.sync.Discovery {
            override fun announce(port: Int, deviceId: String, name: String) = Unit

            override fun stopAnnounce() = Unit

            override fun find() = emptyFlow<com.luk3rr.mind.core.sync.DiscoveredPeer>()
        },
        window = PairingWindow({ DEVICE_NOW }, ::newPairingSecret),
        proofs = HmacPairingProofs,
        ids = IdSource { java.util.UUID.randomUUID().toString() },
        scope = scope,
        nowMs = { DEVICE_NOW },
        appVersion = "test",
        localHost = { "127.0.0.1" },
        writes = core.syncWrites,
        acervo = core.syncAcervo,
    )

    suspend fun topics(): List<String> = topicsOf(1)

    suspend fun topicsOf(workspaceId: Int): List<String> {
        check(core.openWorkspace(workspaceId) is Result.Ok)
        return (core.topics.list(WorkspaceOnlyInput(workspaceId)) as Result.Ok).data.topics.map { it.name }
    }

    suspend fun rename(from: String, to: String) {
        check(core.openWorkspace(1) is Result.Ok)
        val topic = (core.topics.list(WorkspaceOnlyInput(1)) as Result.Ok).data.topics.first { it.name == from }
        check(core.topics.rename(TopicRenameInput(1, topic.id, to)) is Result.Ok)
    }

    fun stop() {
        server.stop()
        (core as DefaultCoreApi).close()
    }
}

/**
 * Copies the data folder of a device that is running. The side files of SQLite (`-shm`, `-wal`) come and go as the
 * device opens and closes a database in the background; one that vanishes during the copy was folded into the
 * database or is built again on open, so it is left out (Windows reports it as a missing source).
 */
internal fun File.copyRunningFolder(target: File) {
    copyRecursively(target, true) { file, error ->
        // Windows also refuses to read the `-shm` of an open database, which is only an index rebuilt on open.
        val gone = error is NoSuchFileException && (file.name.endsWith("-shm") || file.name.endsWith("-wal"))
        if (gone || file.name.endsWith("-shm")) {
            OnErrorAction.SKIP
        } else {
            throw error
        }
    }
}
