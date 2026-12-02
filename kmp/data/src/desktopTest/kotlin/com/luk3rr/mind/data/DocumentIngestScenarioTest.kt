/*
 * Filename: DocumentIngestScenarioTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.ingestion.reflowParagraphs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** Replays the Word and PDF files the TypeScript core imported and checks the materials and chunks. */
class DocumentIngestScenarioTest {
    @Test
    fun wordAndPdfFilesBecomeTheSameMaterialsAndChunks() {
        val steps = Json.parseToJsonElement(fixtureText("documents/documents.json")).jsonArray
        replay("documents", "review", "study", steps).close()
    }

    @Test
    fun theParagraphsOfLineBrokenTextAreRebuiltTheSameWay() {
        for (entry in Json.parseToJsonElement(fixtureText("documents/reflow.json")).jsonArray) {
            val input = entry.jsonObject.getValue("input").jsonPrimitive.content
            val output = entry.jsonObject.getValue("output").jsonPrimitive.content
            assertEquals(output, reflowParagraphs(input), input)
        }
    }
}
