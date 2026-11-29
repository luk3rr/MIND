/*
 * Filename: PracticeFixturesTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun practiceFile(name: String): JsonElement = Json.parseToJsonElement(fixtureText("practice/$name.json"))

/** Every step of a scenario file, wherever it is nested. */
private fun stepsOf(value: JsonElement): List<JsonObject> = when (value) {
    is JsonArray -> value.flatMap { stepsOf(it) }
    is JsonObject -> if ("channel" in value && "ok" in value) listOf(value) else value.values.flatMap { stepsOf(it) }
    else -> emptyList()
}

/** The practice database and its scenario files, as the TypeScript generator wrote them. */
class PracticeFixturesTest {
    private val manifest = Json.parseToJsonElement(fixtureText("db/practice/manifest.json")).jsonObject

    private fun count(name: String) =
        manifest.getValue("counts").jsonObject.getValue(name).jsonPrimitive.content.toInt()

    @Test
    fun theRowsOfEveryKindReadBackFromThePracticeDatabase() {
        val replay = ScenarioReplay(copyFixtureDataDir("practice", "study"), "study")
        try {
            fun shape(kind: String, schemaOf: JsonElement? = null) = JsonObject(
                buildMap {
                    put("kind", JsonPrimitive(kind))
                    schemaOf?.let { put("schemaOf", it) }
                },
            )
            val practice = replay.rows(shape("practice")).jsonObject
            assertEquals(count("attempts"), practice.getValue("attemptCount").jsonPrimitive.content.toInt())
            assertEquals(count("pretestAttempts"), practice.getValue("pretestCount").jsonPrimitive.content.toInt())
            assertEquals(6, practice.getValue("attempts").jsonArray.size)
            val pretest = replay.rows(shape("pretest")).jsonObject
            assertEquals(count("pretestAttempts"), pretest.getValue("pretest").jsonArray.size)
            assertEquals(0, replay.rows(shape("notebook")).jsonObject.getValue("cards").jsonArray.size)
            assertEquals(count("topics"), replay.rows(shape("topics")).jsonObject.getValue("topics").jsonArray.size)
            val registry = replay.rows(shape("workspaces", JsonPrimitive(1))).jsonObject
            assertEquals(1, registry.getValue("workspaces").jsonArray.size)
            assertTrue(registry.getValue("schema").jsonObject.getValue("hasFiles") is JsonPrimitive)
        } finally {
            replay.close()
        }
    }

    @Test
    fun everyScenarioFileHasStepsWithAnAnswerAndTheRowsItChanged() {
        for (name in listOf("practice", "pretest", "notebook", "topics", "workspaces")) {
            val steps = stepsOf(practiceFile(name))
            assertTrue(steps.size >= 5, "$name has steps")
            assertTrue(steps.any { it.getValue("ok").jsonPrimitive.content == "true" }, "$name has an answer")
            assertTrue(steps.any { it.getValue("ok").jsonPrimitive.content == "false" }, "$name has a refusal")
            assertTrue(steps.all { "rows" in it } || name == "practice", "$name records rows")
        }
    }
}
