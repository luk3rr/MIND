/*
 * Filename: WebIngestScenarioTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.ingestion.pageLabel
import com.luk3rr.mind.core.ingestion.validateUrl
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** Replays the web pages the TypeScript core imported and checks the materials and chunks. */
class WebIngestScenarioTest {
    @Test
    fun webPagesBecomeTheSameMaterialsAndChunks() {
        val steps = Json.parseToJsonElement(fixtureText("web/web.json")).jsonArray
        replay("web", "review", "study", steps).close()
    }

    @Test
    fun anAddressNamesTheMaterialTheSameWay() {
        for (entry in Json.parseToJsonElement(fixtureText("web/addresses.json")).jsonArray) {
            fun text(name: String) = entry.jsonObject.getValue(name).jsonPrimitive.content
            val label = pageLabel(validateUrl(JvmWebPages, text("url")).second)
            assertEquals(text("host") to text("filename"), label.title to label.filename, text("url"))
        }
    }
}
