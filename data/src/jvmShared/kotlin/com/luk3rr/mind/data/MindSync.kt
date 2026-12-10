/*
 * Filename: MindSync.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.RandomIds
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.sync.Discovery
import com.luk3rr.mind.core.sync.PairingWindow
import com.luk3rr.mind.core.sync.PeerConnector
import com.luk3rr.mind.core.sync.SyncApi
import com.luk3rr.mind.core.sync.SyncEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** The port the server tries first, so a typed address keeps working after the app restarts. */
const val DEFAULT_SYNC_PORT = 47_653

/**
 * Puts the synchronization together over the real files and the network for a data folder. Nothing here writes in
 * a folder the app does not own: the identity is made only after the folder carries the marker of the app.
 */
object MindSync {
    /** The core the app uses, whose open workspaces the synchronization exchanges. */
    fun openCore(
        dataDir: String,
        nowMs: () -> Long,
        tzOffset: (Long) -> Int = MindCore::deviceTzOffset,
        appVersion: String = "0.0.0",
    ): CoreApi = MindCore.open(dataDir, nowMs, tzOffset, appVersion)

    /**
     * The synchronization of a data folder, or `null` while the folder is not the app's own copy. [discovery] is the
     * platform's way to find devices; [deviceName] is what the other devices call this one.
     */
    fun open(
        dataDir: String,
        core: CoreApi,
        discovery: Discovery,
        deviceName: String,
        nowMs: () -> Long,
        appVersion: String = "",
    ): SyncApi? {
        if (!File(dataDir, FOLDER_MARKER_FILE).isFile || core !is DefaultCoreApi) return null
        val identity = DeviceIdentity.loadOrCreate(dataDir, deviceName, RandomIds, nowMs)
        val state = FileSyncState(dataDir)
        val server = TlsSyncServer(
            identity,
            callerOf = { fingerprint ->
                kotlinx.coroutines.runBlocking {
                    state.paired().firstOrNull { it.fingerprint == fingerprint }?.deviceId
                }
            },
            preferredPort = DEFAULT_SYNC_PORT,
        )
        return SyncEngine(
            identity = identity,
            state = state,
            kept = FileSyncHistory(dataDir),
            snapshots = FileSnapshotStore(dataDir, MindCore.known, nowMs),
            catalog = core.syncCatalog,
            planning = core.syncPlanning,
            connector = PeerConnector { address, fingerprint -> TlsPeerClient(identity, address, fingerprint) },
            server = server,
            discovery = discovery,
            window = PairingWindow(nowMs, ::newPairingSecret),
            proofs = HmacPairingProofs,
            ids = IdSource { RandomIds.newId() },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            nowMs = nowMs,
            appVersion = appVersion,
            localHost = ::localNetworkHost,
            writes = core.syncWrites,
            collections = core.syncCollections,
            originalFiles = FileOriginalFiles(dataDir),
            defaultPort = DEFAULT_SYNC_PORT,
            acervo = core.syncAcervo,
        )
    }
}
