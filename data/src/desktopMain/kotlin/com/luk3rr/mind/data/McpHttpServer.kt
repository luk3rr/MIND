/*
 * Filename: McpHttpServer.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.mcp.McpServer
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.BindException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.concurrent.Executors

/** The port the MCP server tries first, so the address in the client keeps working after a restart. */
const val DEFAULT_MCP_PORT = 47_654

private const val MAX_BODY = 4 * 1024 * 1024
private const val WORKERS = 4
private const val BEARER = "Bearer "
private const val HTTP_OK = 200
private const val HTTP_ACCEPTED = 202
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404
private const val HTTP_NOT_ALLOWED = 405
private const val HTTP_TOO_BIG = 413
private const val HTTP_UNAVAILABLE = 503

/**
 * The MCP protocol over HTTP (the Streamable HTTP transport, JSON answers only), built on the HTTP server of the JDK so
 * the app takes no new dependency. It listens only on the loopback address, serves only `/mcp`, asks for the token in
 * `Authorization: Bearer`, and refuses any request that carries an `Origin` (a web page) or a `Host` that is not the
 * loopback one (a rebinding of a name to this address).
 */
class McpHttpServer private constructor(
    private val http: HttpServer,
    private val token: () -> String,
    private val server: () -> McpServer?,
) : AutoCloseable {
    val port: Int get() = http.address.port

    init {
        http.createContext("/mcp") { exchange ->
            exchange.use { answer(it) }
        }
        http.executor =
            Executors.newFixedThreadPool(WORKERS) { task -> Thread(task, "mind-mcp").apply { isDaemon = true } }
        http.start()
    }

    private fun answer(exchange: HttpExchange) {
        val refusal = refusal(exchange)
        if (refusal != null) {
            send(exchange, refusal, "")
            return
        }
        val declared = exchange.requestHeaders.getFirst("Content-Length")?.toLongOrNull()
        if (declared != null && declared > MAX_BODY) return send(exchange, HTTP_TOO_BIG, "")
        val body = exchange.requestBody.readNBytes(MAX_BODY + 1)
        if (body.size > MAX_BODY) return send(exchange, HTTP_TOO_BIG, "")
        val current = server() ?: return send(exchange, HTTP_UNAVAILABLE, "")
        val text = runBlocking { current.handle(body.decodeToString(), exchange.requestHeaders.getFirst("User-Agent")) }
        if (text == null) send(exchange, HTTP_ACCEPTED, "") else send(exchange, HTTP_OK, text, "application/json")
    }

    /** The status that refuses the request, or `null` when it may go on. */
    private fun refusal(exchange: HttpExchange): Int? {
        val headers = exchange.requestHeaders
        return when {
            !loopbackHost(headers.getFirst("Host")) -> HTTP_FORBIDDEN
            headers.getFirst("Origin") != null -> HTTP_FORBIDDEN
            !tokenMatches(headers.getFirst("Authorization")) -> HTTP_UNAUTHORIZED
            exchange.requestURI.path != "/mcp" -> HTTP_NOT_FOUND
            exchange.requestMethod != "POST" -> HTTP_NOT_ALLOWED
            else -> null
        }
    }

    private fun loopbackHost(host: String?): Boolean {
        val name = host?.substringBeforeLast(':', host)?.removeSurrounding("[", "]") ?: return false
        return name == "127.0.0.1" || name == "localhost" || name == "::1"
    }

    private fun tokenMatches(header: String?): Boolean {
        val sent = header?.takeIf { it.startsWith(BEARER) }?.removePrefix(BEARER) ?: return false
        val expected = token()
        return expected.isNotEmpty() &&
            MessageDigest.isEqual(sent.encodeToByteArray(), expected.encodeToByteArray())
    }

    private fun send(exchange: HttpExchange, status: Int, text: String, type: String? = null) {
        val bytes = text.encodeToByteArray()
        type?.let { exchange.responseHeaders.add("Content-Type", it) }
        if (status == HTTP_NOT_ALLOWED) exchange.responseHeaders.add("Allow", "POST")
        if (bytes.isEmpty()) {
            exchange.sendResponseHeaders(status, -1)
        } else {
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.write(bytes)
        }
    }

    override fun close() = http.stop(0)

    companion object {
        /**
         * Starts listening on the loopback address, on [preferredPort] when free and on any free port otherwise.
         * [token] is read at each request, so a new token takes effect at once.
         */
        fun start(preferredPort: Int, token: () -> String, server: () -> McpServer?): McpHttpServer {
            val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
            val http = try {
                HttpServer.create(InetSocketAddress(loopback, preferredPort), 0)
            } catch (@Suppress("SwallowedException") busy: BindException) {
                HttpServer.create(InetSocketAddress(loopback, 0), 0)
            }
            return McpHttpServer(http, token, server)
        }
    }
}
