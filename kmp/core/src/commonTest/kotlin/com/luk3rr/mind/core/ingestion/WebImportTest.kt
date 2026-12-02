/*
 * Filename: WebImportTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

import com.luk3rr.mind.core.contract.ErrorCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Addresses of the shape `scheme://[user@]host/path`, and pages served from a table. */
private class TableWeb(private val served: Map<String, () -> PageReply>) : WebPages {
    override fun parse(url: String): WebAddress? {
        if ("://" !in url) return null
        val rest = url.substringAfter("://")
        val authority = rest.substringBefore('/')
        val path = "/" + rest.substringAfter('/', "")
        return WebAddress(url, url.substringBefore("://"), authority.substringAfter('@'), path, '@' in authority)
    }

    override fun resolve(base: String, location: String) = location.takeUnless { it == "?" }

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Int, maxBytes: Int) =
        served.getValue(url)()
}

private fun page(
    status: Int = 200,
    type: String? = "text/html; charset=utf-8",
    location: String? = null,
    size: Int = 1,
) = { PageReply(status, type, location, ByteArray(size)) }

class WebImportTest {
    private suspend fun refusal(vararg served: Pair<String, () -> PageReply>): ExtractionException =
        assertFailsWith<ExtractionException> { fetchPage(TableWeb(served.toMap()), served.first().first) }

    @Test
    fun onlyPlainWebAddressesAreAccepted() {
        val web = TableWeb(emptyMap())
        assertEquals("http://x/a", validateUrl(web, "  http://x/a ").first)
        listOf("", "x", "ftp://x", "http:///a", "http://u@x/", "http://x/" + "a".repeat(2100)).forEach {
            assertEquals(ErrorCode.VALIDATION_ERROR, assertFailsWith<ExtractionException> { validateUrl(web, it) }.code)
        }
        assertEquals("x" to "b", pageLabel(validateUrl(web, "http://x/a/b/").second).let { it.title to it.filename })
        assertEquals("x", pageLabel(validateUrl(web, "http://x/").second).filename)
    }

    @Test
    fun aPageIsFollowedThroughItsRedirects() = runTest {
        val web = TableWeb(mapOf("http://x/a" to page(301, location = "http://y/b"), "http://y/b" to page()))
        assertEquals("http://y/b", fetchPage(web, "http://x/a").finalUrl)
    }

    @Test
    fun whatCannotBeDownloadedSaysWhy() = runTest {
        assertEquals("A página respondeu HTTP 500.", refusal("http://x/" to page(500)).message)
        assertEquals(
            "O endereço não é uma página de texto (tipo 'desconhecido').",
            refusal("http://x/" to page(type = null)).message,
        )
        assertEquals("A página passa do limite de 5 MB.", refusal("http://x/" to page(size = 5_242_881)).message)
        assertEquals("A página redireciona vezes demais.", refusal("http://x/" to page(302)).message)
        assertEquals(
            "A página redireciona vezes demais.",
            refusal("http://x/" to page(302, location = "http://x/")).message,
        )
        assertEquals(ErrorCode.VALIDATION_ERROR, refusal("http://x/" to page(302, location = "?")).code)
        assertEquals(
            "A página demorou demais para responder.",
            refusal(
                "http://x/" to {
                    throw PageTimeoutException()
                },
            ).message,
        )
        assertEquals(
            "Não foi possível baixar a página (falha de rede).",
            refusal("http://x/" to { error("sem rede") }).message,
        )
    }
}
