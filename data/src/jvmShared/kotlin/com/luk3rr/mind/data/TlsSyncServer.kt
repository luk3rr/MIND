/*
 * Filename: TlsSyncServer.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.SyncHandlers
import com.luk3rr.mind.core.sync.SyncServer
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.security.cert.X509Certificate
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket

private const val BACKLOG = 50
private const val READ_TIMEOUT_MS = 30_000

/**
 * The server of the LAN sync: HTTPS with TLS 1.3 in which the client must show a certificate too. The device behind
 * the certificate is found by its fingerprint with [callerOf]; a stranger may only pair. Nothing listens before
 * [start] or after [stop], which only returns once the port is really closed. [log] receives events without secrets
 * or contents.
 */
class TlsSyncServer(
    private val identity: DeviceIdentity,
    private val callerOf: (fingerprint: String) -> String?,
    private val log: (String) -> Unit = {},
    private val bindTo: InetAddress? = null,
    /** The port to listen on when it is free, so the address stays the same between runs; `0` picks any. */
    private val preferredPort: Int = 0,
) : SyncServer {
    private var socket: ServerSocket? = null
    private var workers: ExecutorService? = null
    private var acceptor: Thread? = null

    override suspend fun start(handlers: SyncHandlers): Int {
        socket?.let { return it.localPort }
        val server = listen()
        server.enabledProtocols = arrayOf(TLS_PROTOCOL)
        server.needClientAuth = true
        val pool = Executors.newCachedThreadPool { task -> Thread(task, "mind-sync").also { it.isDaemon = true } }
        socket = server
        workers = pool
        val routes = SyncRoutes(handlers)
        acceptor = Thread({ acceptLoop(server, pool, routes) }, "mind-sync-accept").also {
            it.isDaemon = true
            it.start()
        }
        log("sync server listening")
        return server.localPort
    }

    /** The preferred port when it is free, otherwise any free one. */
    private fun listen(): SSLServerSocket {
        val factory = serverContext(identity).serverSocketFactory
        val socket = runCatching { factory.createServerSocket(preferredPort, BACKLOG, bindTo) }
            .getOrElse { factory.createServerSocket(0, BACKLOG, bindTo) }
        return socket as SSLServerSocket
    }

    private fun acceptLoop(server: ServerSocket, pool: ExecutorService, routes: SyncRoutes) {
        while (!server.isClosed) {
            try {
                val client = server.accept() as SSLSocket
                pool.execute { serve(client, routes) }
            } catch (@Suppress("SwallowedException") error: IOException) {
                if (!server.isClosed) log("accept failed")
            }
        }
    }

    private fun serve(client: SSLSocket, routes: SyncRoutes) {
        client.use {
            try {
                client.soTimeout = READ_TIMEOUT_MS
                client.tcpNoDelay = true
                client.startHandshake()
                val certificate = client.session.peerCertificates.first() as X509Certificate
                val fingerprint = fingerprintOf(certificate)
                val request = readRequest(java.io.BufferedInputStream(client.inputStream))
                routes.handle(
                    request,
                    Peer(fingerprint, callerOf(fingerprint), client.inetAddress.hostAddress.orEmpty()),
                    client.outputStream,
                )
                client.outputStream.flush()
            } catch (error: IOException) {
                log("connection dropped: ${error.javaClass.simpleName} ${error.message}")
            }
        }
    }

    override fun stop() {
        socket?.close()
        // While a thread is inside `accept`, closing the socket only asks it to leave: the port goes on taking
        // connections until it has.
        acceptor?.join()
        workers?.shutdownNow()
        acceptor = null
        socket = null
        workers = null
        log("sync server stopped")
    }
}
