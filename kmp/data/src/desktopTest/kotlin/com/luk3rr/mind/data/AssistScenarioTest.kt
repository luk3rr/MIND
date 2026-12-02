/*
 * Filename: AssistScenarioTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.contract.AssistInput
import com.luk3rr.mind.core.contract.Result
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Replays what the TypeScript core recorded for the model's help with an item, with the same scripted model. */
class AssistScenarioTest {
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
    fun theHelpOfTheModelAnswersLikeTheTypeScriptCoreDoes() {
        val steps = Json.parseToJsonElement(fixtureText("assist/assist.json")).jsonArray
        replayOver(preparedDir(), "assist", "study", steps, ScriptedProvider()).close()
    }

    @Test
    fun theMessagesSentToTheModelAreTheSameAsTheTypeScriptCoreSends() {
        val recorded = Json.parseToJsonElement(fixtureText("assist/prompts.json")).jsonArray
        val provider = ScriptedProvider()
        val replay = ScenarioReplay(preparedDir(), "study", model = provider)
        runBlocking {
            replay.start()
            replay.nowMs = java.time.Instant.parse("2026-03-15T12:00:00Z").toEpochMilli()
            for (entry in recorded) {
                val request = entry.jsonObject.getValue("request").jsonObject
                val input = JsonObject(request + ("workspaceId" to JsonPrimitive(1)))
                val before = provider.calls.size
                assertIs<Result<*>>(
                    replay.core.assist.improve(Json.decodeFromJsonElement(AssistInput.serializer(), input)),
                )
                val sent = provider.calls[before]
                val expected = entry.jsonObject.getValue("messages").jsonArray.map {
                    it.jsonObject.getValue("role").jsonPrimitive.content to
                        it.jsonObject.getValue("content").jsonPrimitive.content
                }
                assertEquals(expected, sent.map { it.role to it.content }, request.toString())
            }
        }
        replay.close()
    }
}
