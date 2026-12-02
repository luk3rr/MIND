/*
 * Filename: ScriptedPages.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.ingestion.PageReply
import com.luk3rr.mind.core.ingestion.PageTimeoutException
import com.luk3rr.mind.core.ingestion.WebPages
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException

private const val OK = 200

/** The web as a step of a scenario scripts it; addresses are read by the real code. */
internal class ScriptedPages(private val real: WebPages = JvmWebPages) : WebPages by real {
    var served = JsonObject(emptyMap())

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Int, maxBytes: Int): PageReply {
        val page = served[url]?.jsonObject
        fun text(name: String) = page?.get(name)?.jsonPrimitive?.content
        if (text("error") == "timeout") throw PageTimeoutException()
        if (page == null || text("error") != null) throw IOException("no page at $url")
        val status = page["status"]?.jsonPrimitive?.int ?: OK
        return PageReply(status, text("type"), text("location"), text("body").orEmpty().encodeToByteArray())
    }
}
