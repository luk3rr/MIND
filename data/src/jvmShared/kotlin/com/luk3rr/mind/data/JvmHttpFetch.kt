/*
 * Filename: JvmHttpFetch.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.settings.HttpFetch
import com.luk3rr.mind.core.settings.HttpReply
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI

/** Asks over the network with the HTTP client every JVM and Android has. */
internal object JvmHttpFetch : HttpFetch {
    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Int): HttpReply =
        send("GET", url, headers, null, timeoutMs)

    override suspend fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int): HttpReply =
        send("POST", url, headers, body, timeoutMs)

    private suspend fun send(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        timeoutMs: Int,
    ): HttpReply = withContext(Dispatchers.IO) {
        val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.encodeToByteArray()) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            HttpReply(status, stream?.use { it.readBytes().decodeToString() }.orEmpty())
        } finally {
            connection.disconnect()
        }
    }
}
