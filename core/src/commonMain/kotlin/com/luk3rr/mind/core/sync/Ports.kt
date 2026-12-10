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

/** The proofs of the pairing secret (docs/sync-protocol.md, section 4); the platform computes the HMAC. */
fun interface PairingProofs {
    /** The proof of [secret] for the connection between the two certificates, of the server and of the client. */
    fun proof(secret: String, serverFingerprint: String, clientFingerprint: String, role: String): String
}

/** The roles in a pairing proof. */
const val PROOF_CLIENT = "client"
const val PROOF_SERVER = "server"

/** The client side of the protocol, towards one peer. Failures are [SyncException]s. */
interface PeerClient {
    suspend fun hello(): Hello

    /**
     * Pairs with the device. [build] makes the request once the TLS handshake is done and the fingerprint of the
     * certificate of the device is known (it is what the proof is bound to).
     */
    suspend fun pair(build: (serverFingerprint: String) -> PairRequest): PairReply

    suspend fun workspaces(): List<WorkspaceEntry>

    /** Tells the device the workspaces deleted here and answers the ones deleted there. */
    suspend fun deletions(mine: Deletions): Deletions

    suspend fun changes(syncId: String, request: ChangesRequest): ChangeBatch

    suspend fun result(syncId: String, result: ExchangeResult)

    suspend fun createSnapshot(syncId: String, request: SnapshotRequest): SnapshotManifest

    suspend fun download(snapshotId: String, sink: ByteSink)

    /**
     * Streams the file of the workspace [syncId] whose SHA-256 is [hash] (a picture or the original of a material),
     * from its byte [from] on; `FILE_MISSING` when the device does not have it.
     */
    suspend fun file(syncId: String, hash: String, sink: ByteSink, from: Long = 0)

    /** Asks the device to fetch the changes of [syncId]; [port] is where this device listens, `0` if it does not. */
    suspend fun requestPull(syncId: String, port: Int)
}

/**
 * What the server does for each request. [caller] is the device id of the paired peer that asked
 * (the transport has already checked its certificate); `pair` is the only call open to strangers.
 */
interface SyncHandlers {
    /** [remoteHost] is the address the request came from. */
    suspend fun pair(request: PairRequest, remoteHost: String): PairReply

    /**
     * The paired device [caller] is asking something from [remoteHost]; [exchange] says that this request is part of
     * an exchange of data, not only a greeting or a notice.
     */
    suspend fun contacted(caller: String, remoteHost: String, exchange: Boolean)

    suspend fun hello(caller: String): Hello

    suspend fun workspaces(caller: String): List<WorkspaceEntry>

    /** Takes the workspaces [caller] deleted (deleting them here too) and answers the ones deleted here. */
    suspend fun deletions(caller: String, theirs: Deletions): Deletions

    suspend fun changes(caller: String, syncId: String, request: ChangesRequest): ChangeBatch

    suspend fun result(caller: String, syncId: String, result: ExchangeResult)

    suspend fun createSnapshot(caller: String, syncId: String, request: SnapshotRequest): SnapshotManifest

    suspend fun download(caller: String, snapshotId: String, sink: ByteSink)

    suspend fun file(caller: String, syncId: String, hash: String, sink: ByteSink, from: Long = 0)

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

    /** Looks for the devices again; the ones that answer come out of [find], even if they were already there. */
    fun search() = Unit

    /** The devices that announce themselves, as they appear. */
    fun find(): Flow<DiscoveredPeer>
}
