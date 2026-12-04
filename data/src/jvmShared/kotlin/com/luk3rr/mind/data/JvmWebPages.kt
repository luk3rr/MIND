/*
 * Filename: JvmWebPages.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.ingestion.PageReply
import com.luk3rr.mind.core.ingestion.PageTimeoutException
import com.luk3rr.mind.core.ingestion.WebAddress
import com.luk3rr.mind.core.ingestion.WebPages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.IDN
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URL

private val DEFAULT_PORTS = mapOf("http" to 80, "https" to 443)
private const val UNSAFE = " \"<>`{}"
private const val FIRST_PRINTABLE = 0x21
private const val LAST_PRINTABLE = 0x7e
private const val BYTE = 0xff
private const val HEX = 16

/** Percent-encodes what a browser does not send as written; what is already encoded stays. */
private fun encode(text: String): String = buildString {
    for (byte in text.encodeToByteArray()) {
        val code = byte.toInt() and BYTE
        if (code in FIRST_PRINTABLE..LAST_PRINTABLE && code.toChar() !in UNSAFE) {
            append(code.toChar())
        } else {
            append('%').append(code.toString(HEX).uppercase().padStart(2, '0'))
        }
    }
}

/** A path without its `.` and `..` segments. */
private fun withoutDots(path: String): String {
    val kept = mutableListOf<String>()
    val segments = path.removePrefix("/").split('/')
    segments.forEachIndexed { index, segment ->
        val last = index == segments.lastIndex
        when (segment.lowercase()) {
            ".", "%2e" -> if (last) kept += ""

            "..", ".%2e", "%2e.", "%2e%2e" -> {
                kept.removeLastOrNull()
                if (last) kept += ""
            }

            else -> kept += segment
        }
    }
    return "/" + kept.joinToString("/")
}

private fun addressOf(url: URL): WebAddress? {
    val protocol = url.protocol.lowercase()
    if (protocol !in DEFAULT_PORTS) return WebAddress(url.toString(), protocol, url.host.orEmpty(), url.path, false)
    val name = try {
        IDN.toASCII(url.host.lowercase())
    } catch (invalid: IllegalArgumentException) {
        return null.also { invalid.message }
    }
    if (name.any { it.isWhitespace() }) return null
    val host = if (url.port < 0 || url.port == DEFAULT_PORTS[protocol]) name else "$name:${url.port}"
    val path = withoutDots(encode(url.path.replace('\\', '/')))
    val query = url.query?.let { "?${encode(it)}" }.orEmpty()
    val fragment = url.ref?.let { "#${encode(it)}" }.orEmpty()
    val credentials = !url.userInfo.isNullOrEmpty()
    val user = if (credentials) "${url.userInfo}@" else ""
    return WebAddress("$protocol://$user$host$path$query$fragment", protocol, host, path, credentials)
}

/** At most [limit] bytes of a stream. */
private fun InputStream.upTo(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/** Web pages over the HTTP client every JVM and Android has. */
// The deprecated URL constructors accept addresses as people paste them (spaces, accents); URI rejects those.
@Suppress("DEPRECATION")
internal object JvmWebPages : WebPages {
    override fun parse(url: String): WebAddress? = try {
        addressOf(URL(url))
    } catch (unknown: MalformedURLException) {
        // A scheme Java does not know is still an address, just not one of the web.
        val scheme = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):").find(url)?.groupValues?.get(1)
        scheme?.let { WebAddress(url, it.lowercase(), "", "", false) }.also { unknown.message }
    }

    override fun resolve(base: String, location: String): String? = try {
        addressOf(URL(URL(base), location))?.href
    } catch (unknown: MalformedURLException) {
        parse(location)?.href.also { unknown.message }
    }

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Int, maxBytes: Int): PageReply =
        withContext(Dispatchers.IO) {
            val connection = URL(parse(url)?.href ?: url).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = timeoutMs
                connection.readTimeout = timeoutMs
                headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
                val status = connection.responseCode
                val body = if (status in
                    200..299
                ) {
                    connection.inputStream.use { it.upTo(maxBytes + 1) }
                } else {
                    ByteArray(0)
                }
                PageReply(status, connection.contentType, connection.getHeaderField("Location"), body)
            } catch (slow: SocketTimeoutException) {
                throw PageTimeoutException().apply { initCause(slow) }
            } finally {
                connection.disconnect()
            }
        }
}
