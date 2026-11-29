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
 * [start] or after [stop]. [log] receives events without secrets or contents.
 */
class TlsSyncServer(
    private val identity: DeviceIdentity,
    private val callerOf: (fingerprint: String) -> String?,
    private val log: (String) -> Unit = {},
    private val bindTo: InetAddress? = null,
) : SyncServer {
    private var socket: ServerSocket? = null
    private var workers: ExecutorService? = null

    override suspend fun start(handlers: SyncHandlers): Int {
        socket?.let { return it.localPort }
        val server = serverContext(
            identity,
        ).serverSocketFactory.createServerSocket(0, BACKLOG, bindTo) as SSLServerSocket
        server.enabledProtocols = arrayOf(TLS_PROTOCOL)
        server.needClientAuth = true
        val pool = Executors.newCachedThreadPool { task -> Thread(task, "mind-sync").also { it.isDaemon = true } }
        socket = server
        workers = pool
        val routes = SyncRoutes(handlers)
        pool.execute { acceptLoop(server, pool, routes) }
        log("sync server listening")
        return server.localPort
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
                client.startHandshake()
                val certificate = client.session.peerCertificates.first() as X509Certificate
                val fingerprint = fingerprintOf(certificate)
                val request = readRequest(client.inputStream)
                routes.handle(
                    request,
                    Peer(fingerprint, callerOf(fingerprint), client.inetAddress.hostAddress.orEmpty()),
                    client.outputStream,
                )
                client.outputStream.flush()
            } catch (@Suppress("SwallowedException") error: IOException) {
                log("connection dropped")
            }
        }
    }

    override fun stop() {
        socket?.close()
        workers?.shutdownNow()
        socket = null
        workers = null
        log("sync server stopped")
    }
}
