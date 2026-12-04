/*
 * Filename: PracticeScenarioTest.kt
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
import java.io.File
import kotlin.test.Test

private fun practiceScenario(name: String): JsonObject =
    Json.parseToJsonElement(fixtureText("practice/$name.json")).jsonObject

/** Replays the recorded practice scenarios over a copy of the practice workspace. */
class PracticeScenarioTest {
    private val practice = practiceScenario("practice")

    @Test
    fun theQueueTheCountsAndTheFacetsAreTheSameForEveryFilterAndMix() {
        replay("queue", "practice", "study", practice.getValue("queue").jsonArray).close()
    }

    @Test
    fun answeringAndReleasingFeedbackGiveTheSameAnswersAndRowsInEveryMode() {
        val steps = practice.getValue("answer").jsonArray
        replay("answer", "practice", "study", steps).close()
    }

    @Test
    fun theSettingsOfThePracticesAreCheckedAndSavedAsRecorded() {
        replay("settings", "practice", "study", practice.getValue("settings").jsonArray).close()
    }

    @Test
    fun thePretestRoundsAreTheSameAndNeverCountAsPractice() {
        val steps = practiceScenario("pretest").getValue("rounds").jsonArray
        replay("pretest", "practice", "study", steps).close()
    }

    @Test
    fun theNotebookListsTheSameErrorsAndMakesTheSameCards() {
        val steps = practiceScenario("notebook").getValue("run").jsonArray
        replay("notebook", "practice", "study", steps).close()
    }

    @Test
    fun theTopicsAreRenamedMergedAndDeletedAsRecorded() {
        val steps = practiceScenario("topics").getValue("run").jsonArray
        replay("topics", "practice", "study", steps).close()
    }

    @Test
    fun workspacesAreCreatedRenamedAndDeletedAsRecorded() {
        val steps = practiceScenario("workspaces").getValue("run").jsonArray
        replay("workspaces", "practice", "study", steps).close()
    }
}
