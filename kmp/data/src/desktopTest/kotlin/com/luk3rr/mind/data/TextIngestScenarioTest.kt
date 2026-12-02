/*
 * Filename: TextIngestScenarioTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlin.test.Test

/** Replays the files the TypeScript core imported (Markdown and text) and checks the materials and chunks. */
class TextIngestScenarioTest {
    @Test
    fun textAndMarkdownFilesBecomeTheSameMaterialsAndChunks() {
        val steps = Json.parseToJsonElement(fixtureText("ingest/text.json")).jsonArray
        replay("ingest", "review", "study", steps).close()
    }
}
