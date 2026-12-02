/*
 * Filename: ingestion/WebPages.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

/** A web address taken apart, as a browser reads it; [href] is its normalized text. */
class WebAddress(
    val href: String,
    val protocol: String,
    val host: String,
    val path: String,
    val hasCredentials: Boolean,
)

/** What a server answered to one request; redirects are not followed. */
class PageReply(val status: Int, val contentType: String?, val location: String?, val body: ByteArray)

/** The server took longer than the time given. */
class PageTimeoutException : Exception()

/** The web, as the platform reaches it. */
interface WebPages {
    /** The parts of an absolute address, or `null` when it is not one. */
    fun parse(url: String): WebAddress?

    /** The address a relative [location] means when found at [base], or `null` when it means nothing. */
    fun resolve(base: String, location: String): String?

    /** Asks for a page, reading at most [maxBytes] and one more, which tells it is too large. */
    suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Int, maxBytes: Int): PageReply
}
