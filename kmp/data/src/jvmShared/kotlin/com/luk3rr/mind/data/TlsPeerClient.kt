/*
 * Filename: TlsPeerClient.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.DeviceRef
import com.luk3rr.mind.core.sync.Hello
import com.luk3rr.mind.core.sync.PairRequest
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.PeerClient
import com.luk3rr.mind.core.sync.PullRequest
import com.luk3rr.mind.core.sync.SnapshotManifest
import com.luk3rr.mind.core.sync.SyncError
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.SyncJson
import com.luk3rr.mind.core.sync.VersionVector
import com.luk3rr.mind.core.sync.WorkspaceEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import javax.net.ssl.SSLSocket

private const val CONNECT_TIMEOUT_MS = 5_000
private const val READ_TIMEOUT_MS = 30_000

/**
 * The client of the LAN sync towards one device. It connects only if the certificate of [address] has the fingerprint
 * [expectedFingerprint] (the one pinned when pairing) and it shows its own certificate. Failures of the protocol are
 * [SyncException]s; a network failure is an [IOException].
 */
class TlsPeerClient(
    private val identity: DeviceIdentity,
    private val address: PeerAddress,
    private val expectedFingerprint: String,
) : PeerClient {
    /** The TLS version of the last connection, for tests. */
    @Volatile
    internal var lastProtocol: String? = null

    override suspend fun hello(): Hello = get("/v1/hello", Hello.serializer())

    override suspend fun pair(request: PairRequest): DeviceRef = withContext(Dispatchers.IO) {
        val body = SyncJson.encodeToString(PairRequest.serializer(), request).encodeToByteArray()
        SyncJson.decodeFromString(DeviceRef.serializer(), exchange("POST", "/v1/pair", body, null).decodeToString())
    }

    override suspend fun workspaces(): List<WorkspaceEntry> =
        get("/v1/workspaces", ListSerializer(WorkspaceEntry.serializer()))

    override suspend fun createSnapshot(syncId: String): SnapshotManifest = withContext(Dispatchers.IO) {
        val reply = exchange("POST", "/v1/workspaces/$syncId/snapshots", ByteArray(0), null)
        SyncJson.decodeFromString(SnapshotManifest.serializer(), reply.decodeToString())
    }

    override suspend fun download(snapshotId: String, sink: ByteSink) {
        withContext(Dispatchers.IO) { exchange("GET", "/v1/snapshots/$snapshotId", null, sink) }
    }

    override suspend fun file(syncId: String, hash: String, sink: ByteSink) {
        withContext(Dispatchers.IO) { exchange("GET", "/v1/workspaces/$syncId/files/$hash", null, sink) }
    }

    override suspend fun requestPull(syncId: String, vector: VersionVector, port: Int) {
        withContext(Dispatchers.IO) {
            val body = SyncJson.encodeToString(PullRequest.serializer(), PullRequest(vector, port)).encodeToByteArray()
            exchange("POST", "/v1/workspaces/$syncId/pull-request", body, null)
        }
    }

    private suspend fun <R> get(path: String, answer: KSerializer<R>): R = withContext(Dispatchers.IO) {
        SyncJson.decodeFromString(answer, exchange("GET", path, null, null).decodeToString())
    }

    /** One request on its own connection. The body goes to [sink] when there is one, otherwise it is returned. */
    private fun exchange(method: String, path: String, body: ByteArray?, sink: ByteSink?): ByteArray {
        val socket = clientContext(identity, expectedFingerprint).socketFactory.createSocket() as SSLSocket
        socket.use {
            socket.enabledProtocols = arrayOf(TLS_PROTOCOL)
            socket.soTimeout = READ_TIMEOUT_MS
            socket.connect(InetSocketAddress(address.host, address.port), CONNECT_TIMEOUT_MS)
            socket.startHandshake()
            lastProtocol = socket.session.protocol
            writeRequest(socket.outputStream, method, path, body)
            val head = readHead(socket.inputStream)
            val collected = ByteArrayOutputStream()
            val status = statusOf(head)
            val toSink = sink != null && status < STATUS_BAD_REQUEST
            readBody(socket.inputStream, head) { bytes, length ->
                if (toSink) sink?.write(bytes, 0, length) else collected.write(bytes, 0, length)
            }
            if (status >= STATUS_BAD_REQUEST) throw failureOf(status, collected.toByteArray())
            return collected.toByteArray()
        }
    }

    private fun failureOf(status: Int, body: ByteArray): Exception = try {
        val error = SyncJson.decodeFromString(SyncError.serializer(), body.decodeToString())
        SyncException(error.code, error.message)
    } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
        IOException("The device answered with status $status.")
    }
}
