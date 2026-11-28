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

private fun scenarioFile(name: String): JsonObject = Json.parseToJsonElement(fixtureText("study/$name.json")).jsonObject

/** Replays one list of recorded steps and checks every answer and every recorded row against the TypeScript core. */
private fun replay(label: String, set: String, folder: String, steps: JsonArray): ScenarioReplay = runBlocking {
    val replay = ScenarioReplay(copyFixtureDataDir(set, folder), folder)
    replay.start()
    var checked = 0
    for (element in steps) {
        val step = element.jsonObject
        if (!replay.implements(step.getValue("channel").jsonPrimitive.content)) continue
        val where = "$label: ${step["note"]?.jsonPrimitive?.content ?: step.getValue("channel").jsonPrimitive.content}"
        val answer = replay.run(step)
        assertEquals(step.getValue("ok").jsonPrimitive.content == "true", answer.ok, "$where: ok")
        if (answer.ok) {
            assertEquals(step.getValue("output"), answer.output, "$where: output")
        } else {
            val error = step.getValue("error").jsonObject
            assertEquals(error.getValue("code").jsonPrimitive.content, answer.code, "$where: code")
            assertEquals(error.getValue("message").jsonPrimitive.content, answer.message, "$where: message")
        }
        step["rows"]?.let { recorded: JsonElement -> assertEquals(recorded, replay.rows(recorded), "$where: rows") }
        checked += 1
    }
    assertTrue(checked > 0, "$label: no step was replayed")
    replay
}

/** Keeps the copy the replay wrote where `scripts/parity/reopen.ts` can open it with the TypeScript core. */
private fun keepForTheElectronCore(name: String, replay: ScenarioReplay, last: JsonObject) {
    replay.close()
    val target = File(checkNotNull(System.getProperty("mind.reopenDir")) { "mind.reopenDir is not set" }, name)
    target.deleteRecursively()
    replay.dir.copyRecursively(target)
    val rows = last.getValue("rows").jsonObject
    File(target, "expected.json").writeText(
        buildJsonObject {
            put("workspaceFolder", kotlinx.serialization.json.JsonPrimitive("study"))
            put("cardState", rows.getValue("cardState"))
            put("reviewLog", rows.getValue("reviewLog"))
        }.toString(),
    )
}

class StudyScenarioTest {
    private val rateUndo = scenarioFile("rate-undo")

    @Test
    fun ratingAndUndoingGiveWhatTheTypeScriptCoreGaveAndWriteTheSameRows() {
        replay("history", "study", "study", rateUndo.getValue("history").jsonArray).close()
    }

    @Test
    fun theStudyDayTurnsOverAtFourInTheLocalTime() {
        val steps = rateUndo.getValue("boundary").jsonArray
        val replay = replay("boundary", "study", "study", steps)
        keepForTheElectronCore("rate-undo-boundary", replay, steps.last().jsonObject)
    }

    @Test
    fun undoingWithoutReviewsAnswersNothing() {
        val empty = rateUndo.getValue("empty").jsonObject
        replay("empty", "sample", "sample", empty.getValue("steps").jsonArray).close()
    }

    @Test
    fun theSettingsOfTheStudyAreCheckedAndSavedLikeTheTypeScriptCoreDoes() {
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
    fun theManualTimerAndItsReportsAreTheSameAsTheTypeScriptCore() {
        replay("manual", "study", "study", scenarioFile("time").getValue("manual").jsonArray).close()
    }

    @Test
    fun theAutomaticCountingPausesByFocusAndIdlenessAndEndsWhenLeftPaused() {
        replay("auto", "study", "study", scenarioFile("time").getValue("auto").jsonArray).close()
    }

    @Test
    fun anIntervalThatCrossesTheTurnoverBelongsToTheDayItStartedOn() {
        replay("rollover", "study", "study", scenarioFile("time").getValue("rollover").jsonArray).close()
    }

    @Test
    fun theTimerRefusesWhatTheTypeScriptCoreRefuses() {
        replay("refused", "study", "study", scenarioFile("time").getValue("refused").jsonArray).close()
    }

    @Test
    fun theSettingsOfTheTimerAreCheckedAndSavedLikeTheTypeScriptCoreDoes() {
        replay("time settings", "study", "study", scenarioFile("settings").getValue("time").jsonArray).close()
    }
}
