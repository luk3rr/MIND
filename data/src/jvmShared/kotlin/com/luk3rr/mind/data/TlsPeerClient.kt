/*
 * Filename: TlsPeerClient.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.ChangeBatch
import com.luk3rr.mind.core.sync.ChangesRequest
import com.luk3rr.mind.core.sync.Deletions
import com.luk3rr.mind.core.sync.ExchangeResult
import com.luk3rr.mind.core.sync.Hello
import com.luk3rr.mind.core.sync.PairReply
import com.luk3rr.mind.core.sync.PairRequest
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.PeerClient
import com.luk3rr.mind.core.sync.PeerUnreachableException
import com.luk3rr.mind.core.sync.PullRequest
import com.luk3rr.mind.core.sync.SnapshotManifest
import com.luk3rr.mind.core.sync.SnapshotRequest
import com.luk3rr.mind.core.sync.SyncError
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.SyncJson
import com.luk3rr.mind.core.sync.Unreachable
import com.luk3rr.mind.core.sync.WorkspaceEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket

private const val CONNECT_TIMEOUT_MS = 5_000
private const val READ_TIMEOUT_MS = 30_000

/**
 * The client of the LAN sync towards one device. It connects only if the certificate of [address] has the fingerprint
 * [expectedFingerprint] (the one pinned when pairing) and it shows its own certificate. Failures of the protocol are
 * [SyncException]s; a connection that cannot be opened is a [PeerUnreachableException] and one that drops later an
 * [IOException].
 */
@Suppress("TooManyFunctions") // one function per route of the protocol
class TlsPeerClient(
    private val identity: DeviceIdentity,
    private val address: PeerAddress,
    private val expectedFingerprint: String?,
) : PeerClient {
    /** The TLS version of the last connection, for tests. */
    @Volatile
    internal var lastProtocol: String? = null

    override suspend fun hello(): Hello = get("/v1/hello", Hello.serializer())

    override suspend fun pair(build: (serverFingerprint: String) -> PairRequest): PairReply =
        withContext(Dispatchers.IO) {
            val reply = exchange("POST", "/v1/pair", null) { fingerprint ->
                SyncJson.encodeToString(PairRequest.serializer(), build(fingerprint)).encodeToByteArray()
            }
            SyncJson.decodeFromString(PairReply.serializer(), reply.decodeToString())
        }

    override suspend fun workspaces(): List<WorkspaceEntry> =
        get("/v1/workspaces", ListSerializer(WorkspaceEntry.serializer()))

    override suspend fun deletions(mine: Deletions): Deletions =
        post("/v1/deletions", Deletions.serializer(), mine, Deletions.serializer())

    override suspend fun changes(syncId: String, request: ChangesRequest): ChangeBatch =
        post("/v1/workspaces/$syncId/changes", ChangesRequest.serializer(), request, ChangeBatch.serializer())

    override suspend fun result(syncId: String, result: ExchangeResult) {
        send("/v1/workspaces/$syncId/result", ExchangeResult.serializer(), result)
    }

    override suspend fun createSnapshot(syncId: String, request: SnapshotRequest): SnapshotManifest =
        post("/v1/workspaces/$syncId/snapshots", SnapshotRequest.serializer(), request, SnapshotManifest.serializer())

    override suspend fun download(snapshotId: String, sink: ByteSink) {
        withContext(Dispatchers.IO) { exchange("GET", "/v1/snapshots/$snapshotId", sink) { null } }
    }

    override suspend fun file(syncId: String, hash: String, sink: ByteSink, from: Long) {
        val path = "/v1/workspaces/$syncId/files/$hash" + if (from > 0) "?from=$from" else ""
        withContext(Dispatchers.IO) { exchange("GET", path, sink) { null } }
    }

    override suspend fun requestPull(syncId: String, port: Int) {
        send("/v1/workspaces/$syncId/pull-request", PullRequest.serializer(), PullRequest(port))
    }

    private suspend fun <S> send(path: String, serializer: KSerializer<S>, value: S): ByteArray =
        withContext(Dispatchers.IO) {
            val body = SyncJson.encodeToString(serializer, value).encodeToByteArray()
            exchange("POST", path, null) { body }
        }

    private suspend fun <S, R> post(path: String, serializer: KSerializer<S>, value: S, answer: KSerializer<R>): R =
        SyncJson.decodeFromString(answer, send(path, serializer, value).decodeToString())

    private suspend fun <R> get(path: String, answer: KSerializer<R>): R = withContext(Dispatchers.IO) {
        SyncJson.decodeFromString(answer, exchange("GET", path, null) { null }.decodeToString())
    }

    /** One request on its own connection. The body goes to [sink] when there is one, otherwise it is returned. */
    private fun exchange(
        method: String,
        path: String,
        sink: ByteSink?,
        body: (serverFingerprint: String) -> ByteArray?,
    ): ByteArray {
        check(expectedFingerprint != null || path == "/v1/pair") { "Only pairing may skip the pinned fingerprint." }
        val socket = clientContext(identity, expectedFingerprint).socketFactory.createSocket() as SSLSocket
        socket.use {
            socket.enabledProtocols = arrayOf(TLS_PROTOCOL)
            socket.soTimeout = READ_TIMEOUT_MS
            socket.tcpNoDelay = true
            open(socket)
            lastProtocol = socket.session.protocol
            val server = fingerprintOf(socket.session.peerCertificates.first() as java.security.cert.X509Certificate)
            writeRequest(socket.outputStream, method, path, body(server))
            val reply = java.io.BufferedInputStream(socket.inputStream)
            val head = readHead(reply)
            val collected = ByteArrayOutputStream()
            val status = statusOf(head)
            val toSink = sink != null && status < STATUS_BAD_REQUEST
            readBody(reply, head) { bytes, length ->
                if (toSink) sink.write(bytes, 0, length) else collected.write(bytes, 0, length)
            }
            if (status >= STATUS_BAD_REQUEST) throw failureOf(status, collected.toByteArray())
            return collected.toByteArray()
        }
    }

    /** Connects and proves who is on each end; any failure here means that nothing was asked yet. */
    private fun open(socket: SSLSocket) {
        try {
            socket.connect(InetSocketAddress(address.host, address.port), CONNECT_TIMEOUT_MS)
            socket.startHandshake()
        } catch (error: IOException) {
            throw PeerUnreachableException(whyNot(error), error)
        }
    }

    private fun whyNot(error: IOException) = when {
        error is SSLException -> Unreachable.UNVERIFIED

        // The same type says "refused" (nothing listens there) and "no route" on some systems.
        error is ConnectException && error.message.orEmpty().contains("refused", ignoreCase = true) ->
            Unreachable.NOT_LISTENING

        else -> Unreachable.NO_ANSWER
    }

    private fun failureOf(status: Int, body: ByteArray): Exception = try {
        val error = SyncJson.decodeFromString(SyncError.serializer(), body.decodeToString())
        SyncException(error.code, error.message)
    } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
        IOException("The device answered with status $status.")
    }
}
