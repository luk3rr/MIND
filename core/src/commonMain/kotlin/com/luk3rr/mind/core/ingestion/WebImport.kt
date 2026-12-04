/*
 * Filename: ingestion/WebImport.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.text.trimJs
import kotlinx.coroutines.CancellationException

private const val MAX_PAGE_BYTES = 5 * 1024 * 1024
private const val TIMEOUT_MS = 20_000
private const val MAX_REDIRECTS = 5
private const val MAX_URL_LENGTH = 2048
private const val FIRST_ERROR_STATUS = 400
private const val NOT_WEB = "Use um endereço que comece com http:// ou https://."
private const val TOO_MANY = "A página redireciona vezes demais."
private val REDIRECTS = setOf(301, 302, 303, 307, 308)
private val ALLOWED_TYPES = setOf("text/html", "application/xhtml+xml", "text/plain")
private val HEADERS = mapOf(
    "User-Agent" to "MIND/0.1 (local study tool; user-initiated import)",
    "Accept" to "text/html,application/xhtml+xml,text/plain",
)

/** The name of the file a downloaded page is kept in. */
const val PAGE_NAME = "page.html"

/** The title and the file name a page gets from its address. */
class PageLabel(val title: String, val filename: String)

/** A downloaded page and the address it finally came from. */
internal class FetchedPage(val body: ByteArray, val finalUrl: String)

private fun refusal(message: String): Nothing = throw ExtractionException(ErrorCode.VALIDATION_ERROR, message)

private fun failure(message: String): Nothing = throw ExtractionException(ErrorCode.EXTRACTION_FAILED, message)

/** Accepts only plain http(s) addresses without embedded credentials; answers the address and its parts. */
fun validateUrl(pages: WebPages, raw: String): Pair<String, WebAddress> {
    val url = trimJs(raw)
    if (url.isEmpty() || url.length > MAX_URL_LENGTH) refusal("Informe o endereço da página.")
    val address = pages.parse(url)
    if (address == null || address.protocol !in setOf("http", "https") || address.host.isEmpty()) refusal(NOT_WEB)
    if (address.hasCredentials) refusal("O endereço não pode conter usuário e senha.")
    return url to address
}

fun pageLabel(address: WebAddress): PageLabel {
    val label = sanitizeFilename((address.host + address.path).trimEnd('/')).take(MAX_FILENAME)
    return PageLabel(address.host, label.ifEmpty { address.host })
}

private suspend fun ask(pages: WebPages, url: String): PageReply = try {
    pages.get(url, HEADERS, TIMEOUT_MS, MAX_PAGE_BYTES)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (slow: PageTimeoutException) {
    throw ExtractionException(ErrorCode.EXTRACTION_FAILED, "A página demorou demais para responder.", slow)
} catch (@Suppress("TooGenericExceptionCaught") network: Exception) {
    throw ExtractionException(ErrorCode.EXTRACTION_FAILED, "Não foi possível baixar a página (falha de rede).", network)
}

private fun pageOf(reply: PageReply, url: String): FetchedPage {
    if (reply.status >= FIRST_ERROR_STATUS) failure("A página respondeu HTTP ${reply.status}.")
    val type = trimJs(reply.contentType.orEmpty().substringBefore(';')).lowercase()
    if (type !in
        ALLOWED_TYPES
    ) {
        failure("O endereço não é uma página de texto (tipo '${type.ifEmpty { "desconhecido" }}').")
    }
    if (reply.body.size > MAX_PAGE_BYTES) failure("A página passa do limite de 5 MB.")
    return FetchedPage(reply.body, url)
}

/** Downloads a page, following up to five redirects, within size and time limits. */
internal suspend fun fetchPage(pages: WebPages, url: String): FetchedPage {
    var current = url
    repeat(MAX_REDIRECTS + 1) {
        val reply = ask(pages, current)
        if (reply.status !in REDIRECTS) return pageOf(reply, current)
        val location = reply.location?.ifEmpty { null } ?: failure(TOO_MANY)
        current = validateUrl(pages, pages.resolve(current, location) ?: refusal(NOT_WEB)).first
    }
    failure(TOO_MANY)
}
