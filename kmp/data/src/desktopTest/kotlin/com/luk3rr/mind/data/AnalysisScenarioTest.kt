/*
 * Filename: AnalysisScenarioTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.analysis.buildClassifyMessages
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Replays the analyses the TypeScript core recorded: by itself after an import, and asked for. */
class AnalysisScenarioTest {
    private fun preparedDir(): File {
        val seed = Json.parseToJsonElement(fixtureText("settings/seed.json")).jsonArray.map { it.jsonPrimitive.content }
        val dir = copyFixtureDataDir("review", "study")
        val connection = BundledSQLiteDriver().open(File(dir, "app.db").absolutePath)
        try {
            seed.forEach { connection.execSQL(it) }
        } finally {
            connection.close()
        }
        return dir
    }

    @Test
    fun materialsAreAnalyzedLikeTheTypeScriptCoreDoes() {
        val steps = Json.parseToJsonElement(fixtureText("analysis/analysis.json")).jsonArray
        replayOver(preparedDir(), "analysis", "study", steps, ScriptedProvider()).close()
    }

    @Test
    fun theMessagesOfAWindowAreTheSameAsTheTypeScriptCoreSends() {
        val recorded = Json.parseToJsonElement(fixtureText("analysis/prompts.json")).jsonArray.map { it.jsonObject }
        for (entry in recorded) {
            val window = entry.getValue("window").jsonObject
            val sent = buildClassifyMessages(
                entry.getValue("excerpts").jsonArray.map { it.jsonPrimitive.content },
                window.getValue("number").jsonPrimitive.int,
                window.getValue("of").jsonPrimitive.int,
            )
            val expected = entry.getValue("messages").jsonArray.map {
                it.jsonObject.getValue("role").jsonPrimitive.content to
                    it.jsonObject.getValue("content").jsonPrimitive.content
            }
            assertEquals(expected, sent.map { it.role to it.content })
        }
    }
}
