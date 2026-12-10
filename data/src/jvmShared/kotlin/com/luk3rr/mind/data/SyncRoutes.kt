/*
 * Filename: SyncRoutes.kt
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
import com.luk3rr.mind.core.sync.PullRequest
import com.luk3rr.mind.core.sync.SnapshotManifest
import com.luk3rr.mind.core.sync.SnapshotRequest
import com.luk3rr.mind.core.sync.SyncError
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.SyncHandlers
import com.luk3rr.mind.core.sync.SyncJson
import com.luk3rr.mind.core.sync.WorkspaceEntry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import java.io.OutputStream

private const val JSON = "application/json"
private const val BYTES = "application/octet-stream"
private const val ID_PART = 1
private const val HASH_PART = 3

/** The routes whose use means that the other device is exchanging data with this one. */
private val EXCHANGE_ROUTES = setOf("GET workspaces", "POST workspaces/{}/result")

private fun statusFor(code: SyncErrorCode) = when (code) {
    SyncErrorCode.NOT_PAIRED, SyncErrorCode.PAIR_REFUSED, SyncErrorCode.SYNC_OFF -> STATUS_FORBIDDEN
    SyncErrorCode.SNAPSHOT_GONE, SyncErrorCode.FILE_MISSING -> STATUS_NOT_FOUND
    else -> STATUS_BAD_REQUEST
}

/** Sends the head of a streamed answer when the first byte is written, so a failure before it can still be an error. */
private class StreamedAnswer(private val output: OutputStream) : ByteSink {
    var started = false
        private set

    fun start() {
        if (!started) {
            writeResponseHead(output, STATUS_OK, BYTES, null)
            started = true
        }
    }

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        start()
        output.write(bytes, offset, length)
    }
}

/** Who is on the other end of a connection: its certificate, the paired device behind it (if any) and its address. */
internal class Peer(val fingerprint: String, val caller: String?, val host: String)

/**
 * What the server answers to each request of the protocol (docs/sync-protocol.md, section 6). [caller] is the
 * device id of the paired peer behind the certificate, or `null` for a stranger, who may only pair.
 */
internal class SyncRoutes(private val handlers: SyncHandlers) {
    fun handle(request: HttpRequest, peer: Peer, output: OutputStream) {
        try {
            dispatch(request, peer, output)
        } catch (error: SyncException) {
            answerError(output, error.code, error.message.orEmpty())
        } catch (@Suppress("SwallowedException") error: SerializationException) {
            answerError(output, SyncErrorCode.PROTOCOL_VERSION, "The request could not be read.")
        }
    }

    private fun dispatch(request: HttpRequest, peer: Peer, output: OutputStream) {
        if (request.method == "POST" && request.path == "/v1/pair") {
            pair(request, peer, output)
        } else {
            val device = peer.caller ?: throw SyncException(SyncErrorCode.NOT_PAIRED, "This device is not paired.")
            val path = request.path.substringBefore('?')
            val query = request.path.substringAfter('?', "")
            val parts = path.trim('/').split('/')
            if (parts.firstOrNull() != "v1") throw SyncException(SyncErrorCode.PROTOCOL_VERSION, "Unknown route.")
            authorized(Request(request.method, parts.drop(1), query, request.body), device to peer.host, output)
        }
    }

    /** A request past the pairing: its method, the parts of its path after `v1`, its query and its body. */
    private class Request(val method: String, val parts: List<String>, val query: String, val body: ByteArray)

    /** The byte a file is read from (`?from=N`), 0 when the query does not say. */
    private fun startOf(query: String): Long {
        val given = query.split('&').firstOrNull { it.startsWith("from=") }?.removePrefix("from=") ?: return 0
        return given.toLongOrNull()?.takeIf { it >= 0 }
            ?: throw SyncException(SyncErrorCode.PROTOCOL_VERSION, "The start of the file is not a number.")
    }

    private fun authorized(request: Request, from: Pair<String, String>, out: OutputStream) {
        val (caller, remoteHost) = from
        val method = request.method
        val parts = request.parts
        val body = request.body
        val route = method + " " + parts.mapIndexed { i, part -> if (i == ID_PART) "{}" else part }
            .joinToString("/")
        blocking { handlers.contacted(caller, remoteHost, route in EXCHANGE_ROUTES) }
        when (route) {
            "GET hello" -> answer(out, Hello.serializer(), blocking { handlers.hello(caller) })

            "GET workspaces" ->
                answer(out, ListSerializer(WorkspaceEntry.serializer()), blocking { handlers.workspaces(caller) })

            "POST deletions" -> {
                val theirs = SyncJson.decodeFromString(Deletions.serializer(), body.decodeToString())
                answer(out, Deletions.serializer(), blocking { handlers.deletions(caller, theirs) })
            }

            "POST workspaces/{}/changes" -> {
                val wanted = SyncJson.decodeFromString(ChangesRequest.serializer(), body.decodeToString())
                answer(out, ChangeBatch.serializer(), blocking { handlers.changes(caller, parts[ID_PART], wanted) })
            }

            "POST workspaces/{}/result" -> {
                val result = SyncJson.decodeFromString(ExchangeResult.serializer(), body.decodeToString())
                blocking { handlers.result(caller, parts[ID_PART], result) }
                writeResponseHead(out, STATUS_ACCEPTED, JSON, 0)
            }

            "POST workspaces/{}/snapshots" -> {
                val wanted = SyncJson.decodeFromString(SnapshotRequest.serializer(), body.decodeToString())
                val manifest = blocking { handlers.createSnapshot(caller, parts[ID_PART], wanted) }
                answer(out, SnapshotManifest.serializer(), manifest)
            }

            "GET snapshots/{}" -> stream(out) { sink -> handlers.download(caller, parts[ID_PART], sink) }

            "GET workspaces/{}/files/${parts.getOrNull(HASH_PART)}" ->
                stream(out) { sink ->
                    handlers.file(caller, parts[ID_PART], parts[HASH_PART], sink, startOf(request.query))
                }

            "POST workspaces/{}/pull-request" -> {
                val pull = SyncJson.decodeFromString(PullRequest.serializer(), body.decodeToString())
                blocking { handlers.pullRequested(caller, parts[ID_PART], pull, remoteHost) }
                writeResponseHead(out, STATUS_ACCEPTED, JSON, 0)
            }

            else -> throw SyncException(SyncErrorCode.PROTOCOL_VERSION, "Unknown route.")
        }
    }

    private fun pair(request: HttpRequest, peer: Peer, output: OutputStream) {
        val pairing = SyncJson.decodeFromString(PairRequest.serializer(), request.body.decodeToString())
        if (pairing.certFingerprint != peer.fingerprint) {
            throw SyncException(SyncErrorCode.PAIR_REFUSED, "The certificate shown is not the one in the request.")
        }
        answer(output, PairReply.serializer(), blocking { handlers.pair(pairing, peer.host) })
    }

    private fun answerError(output: OutputStream, code: SyncErrorCode, message: String) {
        answer(output, SyncError.serializer(), SyncError(code, message), statusFor(code))
    }

    private fun <T> answer(output: OutputStream, serializer: KSerializer<T>, value: T, status: Int = STATUS_OK) {
        val body = SyncJson.encodeToString(serializer, value).encodeToByteArray()
        output.write(responseHead(status, JSON, body.size) + body)
    }

    private fun stream(output: OutputStream, block: suspend (ByteSink) -> Unit) {
        val answer = StreamedAnswer(output)
        blocking { block(answer) }
        answer.start()
    }

    private fun <T> blocking(block: suspend () -> T): T = runBlocking { block() }
}
