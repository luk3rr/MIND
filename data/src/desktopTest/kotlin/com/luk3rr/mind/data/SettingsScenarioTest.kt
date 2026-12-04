/*
 * Filename: SettingsScenarioTest.kt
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

/** Replays the settings scenario the TypeScript core recorded, over an `app.db` with the same costs and prices. */
class SettingsScenarioTest {
    @Test
    fun settingsConsentAndCostsAreSavedAndReadLikeTheTypeScriptCoreDoes() {
        val seed = Json.parseToJsonElement(fixtureText("settings/seed.json")).jsonArray.map { it.jsonPrimitive.content }
        val dir = copyFixtureDataDir("review", "study")
        val connection = BundledSQLiteDriver().open(File(dir, "app.db").absolutePath)
        try {
            seed.forEach { connection.execSQL(it) }
        } finally {
            connection.close()
        }
        val steps = Json.parseToJsonElement(fixtureText("settings/settings.json")).jsonArray
        replayOver(dir, "settings", "study", steps).close()
    }
}
