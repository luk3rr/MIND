/*
 * Filename: StudyScenarioTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal fun scenarioFile(name: String): JsonObject =
    Json.parseToJsonElement(fixtureText("study/$name.json")).jsonObject

/** Replays one list of recorded steps and checks every answer and every recorded row against the reference. */
internal fun replay(label: String, set: String, folder: String, steps: JsonArray): ScenarioReplay =
    replayOver(copyFixtureDataDir(set, folder), label, folder, steps)

/** Like [replay], over a data folder the test has already prepared. */
internal fun replayOver(
    dir: java.io.File,
    label: String,
    folder: String,
    steps: JsonArray,
    model: com.luk3rr.mind.core.llm.LlmProvider? = null,
): ScenarioReplay = runBlocking {
    val replay = ScenarioReplay(dir, folder, model = model)
    replay.start()
    var checked = 0
    for (element in steps) {
        val step = element.jsonObject
        if (!replay.implements(step.getValue("channel").jsonPrimitive.content)) continue
        val named = step["note"]?.jsonPrimitive?.content ?: step.getValue("channel").jsonPrimitive.content
        val where = "$label: $named"
        val answer = replay.run(step)
        assertEquals(step.getValue("ok").jsonPrimitive.content == "true", answer.ok, "$where: ok")
        if (answer.ok) {
            val difference = jsonDifference(step.getValue("output"), checkNotNull(answer.output))
            assertEquals(null, difference, "$where: output")
        } else {
            val error = step.getValue("error").jsonObject
            assertEquals(error.getValue("code").jsonPrimitive.content, answer.code, "$where: code")
            assertEquals(error.getValue("message").jsonPrimitive.content, answer.message, "$where: message")
        }
        step["rows"]?.let { recorded: JsonElement ->
            assertEquals(null, jsonDifference(recorded, replay.rows(recorded)), "$where: rows")
        }
        checked += 1
    }
    assertTrue(checked > 0, "$label: no step was replayed")
    replay
}

class StudyScenarioTest {
    private val rateUndo = scenarioFile("rate-undo")

    @Test
    fun ratingAndUndoingGiveTheRecordedAnswersAndRows() {
        replay("history", "study", "study", rateUndo.getValue("history").jsonArray).close()
    }

    @Test
    fun theStudyDayTurnsOverAtFourInTheLocalTime() {
        val steps = rateUndo.getValue("boundary").jsonArray
        replay("boundary", "study", "study", steps).close()
    }

    @Test
    fun undoingWithoutReviewsAnswersNothing() {
        val empty = rateUndo.getValue("empty").jsonObject
        replay("empty", "sample", "sample", empty.getValue("steps").jsonArray).close()
    }

    @Test
    fun theSettingsOfTheStudyAreCheckedAndSavedAsRecorded() {
        val steps = scenarioFile("settings").getValue("study").jsonArray
        replay("settings", "study", "study", steps).close()
    }

    @Test
    fun theQueueAndTheCountsAreTheSameAtEveryTimeAndInEveryTimeZone() {
        val steps = scenarioFile("queue").getValue("clock").jsonArray
        replay("queue", "study", "study", steps).close()
    }

    @Test
    fun theDailyLimitOfNewCardsHoldsTheRestBack() {
        val steps = scenarioFile("queue").getValue("limit").jsonArray
        replay("limit", "study", "study", steps).close()
    }

    @Test
    fun theStatisticsAreTheSameAtEveryTimeAndInEveryTimeZone() {
        replay("stats", "study", "study", scenarioFile("stats").getValue("run").jsonArray).close()
    }
}
