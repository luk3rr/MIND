/*
 * Filename: GenerationScenarioTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Replays the generations the TypeScript core recorded, asking the model exactly what it asked. */
class GenerationScenarioTest {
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
    fun itemsAreGeneratedLikeTheTypeScriptCoreDoes() {
        val steps = Json.parseToJsonElement(fixtureText("generation/generation.json")).jsonArray
        val provider = RecordedProvider(Json.parseToJsonElement(fixtureText("generation/calls.json")).jsonArray)
        try {
            replayOver(preparedDir(), "generation", "study", steps, provider).close()
        } finally {
            assertEquals(emptyList(), provider.unmatched.take(1))
        }
        assertEquals(0, provider.unused, "questions the TypeScript core asked and this one did not")
    }
}
