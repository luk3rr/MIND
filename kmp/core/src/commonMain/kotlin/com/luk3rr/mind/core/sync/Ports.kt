/*
 * Filename: Ports.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.flow.Flow

/** Where another device listens. */
data class PeerAddress(val host: String, val port: Int)

/** A paired device found on the network. */
data class DiscoveredPeer(val deviceId: String, val name: String, val address: PeerAddress)

/** Where downloaded bytes go (a temporary file); the transport never holds a whole snapshot in memory. */
interface ByteSink {
    fun write(bytes: ByteArray, offset: Int, length: Int)
}

/** The client side of the protocol, towards one peer. Failures are [SyncException]s. */
interface PeerClient {
    suspend fun hello(): Hello

    suspend fun pair(request: PairRequest): DeviceRef

    suspend fun workspaces(): List<WorkspaceEntry>

    suspend fun createSnapshot(syncId: String): SnapshotManifest

    suspend fun download(snapshotId: String, sink: ByteSink)

    suspend fun file(syncId: String, hash: String, sink: ByteSink)

    /** Asks the device to fetch the data of [syncId]; [port] is where this device listens, `0` if it does not. */
    suspend fun requestPull(syncId: String, vector: VersionVector, port: Int)
}

/**
 * What the server does for each request. [caller] is the device id of the paired peer that asked
 * (the transport has already checked its certificate); `pair` is the only call open to strangers.
 */
interface SyncHandlers {
    /** [remoteHost] is the address the request came from. */
    suspend fun pair(request: PairRequest, remoteHost: String): DeviceRef

    suspend fun hello(caller: String): Hello

    suspend fun workspaces(caller: String): List<WorkspaceEntry>

    suspend fun createSnapshot(caller: String, syncId: String): SnapshotManifest

    suspend fun download(caller: String, snapshotId: String, sink: ByteSink)

    suspend fun file(caller: String, syncId: String, hash: String, sink: ByteSink)

    suspend fun pullRequested(caller: String, syncId: String, request: PullRequest, remoteHost: String)
}

/** The server side. A port is open only between [start] and [stop]; nothing else in the app listens. */
interface SyncServer {
    /** Starts listening and returns the port in use. */
    suspend fun start(handlers: SyncHandlers): Int

    fun stop()
}

/** Who this device is on the network; the key material stays inside the platform implementation. */
interface Identity {
    val deviceId: String
    val name: String

    /** SHA-256 of the certificate, lowercase hexadecimal. */
    val fingerprint: String
}

/** Finding other devices on the local network. */
interface Discovery {
    fun announce(port: Int, deviceId: String, name: String)

    fun stopAnnounce()

    /** The devices that announce themselves, as they appear. */
    fun find(): Flow<DiscoveredPeer>
}
