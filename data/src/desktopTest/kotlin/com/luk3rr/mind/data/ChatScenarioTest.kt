/*
 * Filename: ChatScenarioTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.chat.CHAT_SCHEMA
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Replays the recorded chat, asking the model exactly what it asked. */
class ChatScenarioTest {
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
    fun theAnswerSchemaIsTheRecordedOne() {
        assertEquals(Json.parseToJsonElement(fixtureText("chat/schema.json")), CHAT_SCHEMA)
    }

    @Test
    fun questionsAreAnsweredAsRecorded() {
        val steps = Json.parseToJsonElement(fixtureText("chat/chat.json")).jsonArray
        val provider = RecordedProvider(Json.parseToJsonElement(fixtureText("chat/calls.json")).jsonArray)
        try {
            replayOver(preparedDir(), "chat", "study", steps, provider).close()
        } finally {
            assertEquals(emptyList(), provider.unmatched.take(1))
        }
        assertEquals(0, provider.unused, "recorded questions that were not asked")
    }
}
