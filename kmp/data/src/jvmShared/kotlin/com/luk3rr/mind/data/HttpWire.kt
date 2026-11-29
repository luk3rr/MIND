/*
 * Filename: HttpWire.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

private const val MAX_HEAD = 16 * 1024
private const val MAX_BODY = 1024 * 1024
private const val CHUNK = 64 * 1024

/** One request or response head: the first line and the headers (names in lowercase). */
internal class Head(val first: String, val headers: Map<String, String>)

/** A request the server read: the small body is already in memory. */
internal class HttpRequest(val method: String, val path: String, val body: ByteArray)

/** Reads up to the empty line that ends a head. */
internal fun readHead(input: InputStream): Head {
    val raw = ByteArrayOutputStream()
    var tail = 0
    while (tail != END_OF_HEAD) {
        val next = input.read()
        if (next < 0 || raw.size() >= MAX_HEAD) throw IOException("The message head is cut or too long.")
        raw.write(next)
        tail = ((tail shl BYTE_BITS) or next) and ALL_BITS
    }
    val lines = raw.toString(Charsets.ISO_8859_1).split("\r\n").filter { it.isNotEmpty() }
    val headers = lines.drop(1).mapNotNull { line ->
        line.indexOf(':').takeIf { it > 0 }?.let { line.substring(0, it).lowercase() to line.substring(it + 1).trim() }
    }.toMap()
    return Head(lines.first(), headers)
}

private const val END_OF_HEAD = 0x0D0A0D0A
private const val BYTE_BITS = 8
private const val ALL_BITS = -1

internal fun readRequest(input: InputStream): HttpRequest {
    val head = readHead(input)
    val parts = head.first.split(' ')
    if (parts.size < 2) throw IOException("Not a request: ${head.first}")
    val length = head.headers["content-length"]?.toIntOrNull() ?: 0
    if (length !in 0..MAX_BODY) throw IOException("The body is too large.")
    return HttpRequest(parts[0], parts[1], input.readNBytes(length))
}

/** Writes a request with a body that is already in memory. */
internal fun writeRequest(output: OutputStream, method: String, path: String, body: ByteArray?) {
    val head = buildString {
        append("$method $path HTTP/1.1\r\nHost: mind\r\nConnection: close\r\n")
        if (body != null) append("Content-Type: application/json\r\nContent-Length: ${body.size}\r\n")
        append("\r\n")
    }
    // One write for the head and the body: two small ones make some TLS stacks (Android's) wait for the first to be
    // acknowledged before the second leaves, which is a delay of seconds.
    output.write(head.toByteArray(Charsets.ISO_8859_1) + (body ?: ByteArray(0)))
    output.flush()
}

internal const val STATUS_OK = 200
internal const val STATUS_ACCEPTED = 202
internal const val STATUS_BAD_REQUEST = 400
internal const val STATUS_FORBIDDEN = 403
internal const val STATUS_NOT_FOUND = 404

private fun reasonOf(status: Int) = when (status) {
    STATUS_OK -> "OK"
    STATUS_ACCEPTED -> "Accepted"
    STATUS_FORBIDDEN -> "Forbidden"
    STATUS_NOT_FOUND -> "Not Found"
    else -> "Error"
}

/** The head of a response; [length] is `null` for a body that ends when the connection does. */
internal fun responseHead(status: Int, contentType: String, length: Int?): ByteArray {
    val head = buildString {
        append("HTTP/1.1 $status ${reasonOf(status)}\r\nContent-Type: $contentType\r\nConnection: close\r\n")
        if (length != null) append("Content-Length: $length\r\n")
        append("\r\n")
    }
    return head.toByteArray(Charsets.ISO_8859_1)
}

internal fun writeResponseHead(output: OutputStream, status: Int, contentType: String, length: Int?) {
    output.write(responseHead(status, contentType, length))
}

/** The status of a response head. */
internal fun statusOf(head: Head): Int =
    head.first.split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("Not a response: ${head.first}")

/** The body that follows a head: its length when it has one, otherwise what is left until the connection ends. */
internal fun readBody(input: InputStream, head: Head, into: (ByteArray, Int) -> Unit) {
    val length = head.headers["content-length"]?.toLongOrNull()
    val buffer = ByteArray(CHUNK)
    var left = length ?: Long.MAX_VALUE
    while (left > 0) {
        val read = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
        if (read < 0) break
        into(buffer, read)
        left -= read
    }
    if (length != null && left > 0) throw IOException("The body is shorter than announced.")
}
