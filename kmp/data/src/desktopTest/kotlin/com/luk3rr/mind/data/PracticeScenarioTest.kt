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

/** Keeps the copy the replay wrote where `scripts/parity/reopen.ts` can open it with the TypeScript core. */
private fun keepForTheElectronCore(name: String, replay: ScenarioReplay, expected: Map<String, JsonElement>) {
    replay.close()
    val target = File(checkNotNull(System.getProperty("mind.reopenDir")) { "mind.reopenDir is not set" }, name)
    target.deleteRecursively()
    replay.dir.copyRecursively(target)
    File(target, "expected.json").writeText(
        JsonObject(
            mapOf(
                "workspaceFolder" to JsonPrimitive("study"),
                "cardState" to JsonArray(emptyList()),
                "reviewLog" to JsonArray(emptyList()),
            ) + expected,
        ).toString(),
    )
}

/** The attempts a step recorded, as `reopen.ts` expects them (booleans, without the ids and the seconds). */
private fun attemptsOf(last: JsonObject): Map<String, JsonElement> {
    val rows = last.getValue("rows").jsonObject.getValue("attempts").jsonArray.map { row ->
        val fields = row.jsonObject
        JsonObject(
            fields.filterKeys { it != "id" && it != "seconds" } +
                ("correct" to JsonPrimitive(fields.getValue("correct").jsonPrimitive.content == "1")),
        )
    }
    return mapOf("attempts" to JsonArray(rows))
}

/** The cards of the notebook a step recorded, as `reopen.ts` expects them. */
private fun errorCardsOf(last: JsonObject): Map<String, JsonElement> {
    val rows = last.getValue("rows").jsonObject.getValue("cards").jsonArray.map { row ->
        val fields = row.jsonObject
        JsonObject(
            mapOf(
                "originItemId" to fields.getValue("originItemId"),
                "kind" to fields.getValue("kind"),
                "status" to fields.getValue("status"),
                "origin" to fields.getValue("origin"),
            ),
        )
    }
    return mapOf("errorCards" to JsonArray(rows))
}

/** The topics a step recorded, as `reopen.ts` expects them. */
private fun topicsOf(last: JsonObject): Map<String, JsonElement> =
    mapOf("topics" to last.getValue("rows").jsonObject.getValue("topics"))

/** The registry a step recorded, as `reopen.ts` expects it. */
private fun workspacesOf(last: JsonObject): Map<String, JsonElement> {
    val rows = last.getValue("rows").jsonObject.getValue("workspaces").jsonArray
    return mapOf("workspaces" to rows)
}

/** Replays the practice scenarios the TypeScript core recorded over a copy of the practice workspace. */
class PracticeScenarioTest {
    private val practice = practiceScenario("practice")

    @Test
    fun theQueueTheCountsAndTheFacetsAreTheSameForEveryFilterAndMix() {
        replay("queue", "practice", "study", practice.getValue("queue").jsonArray).close()
    }

    @Test
    fun answeringAndReleasingFeedbackGiveTheSameAnswersAndRowsInEveryMode() {
        val steps = practice.getValue("answer").jsonArray
        val replay = replay("answer", "practice", "study", steps)
        keepForTheElectronCore("practice-answer", replay, attemptsOf(steps.last { "rows" in it.jsonObject }.jsonObject))
    }

    @Test
    fun theSettingsOfThePracticesAreCheckedAndSavedLikeTheTypeScriptCoreDoes() {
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
        val replay = replay("notebook", "practice", "study", steps)
        keepForTheElectronCore(
            "notebook-cards",
            replay,
            errorCardsOf(
                steps.last {
                    "rows" in it.jsonObject
                }.jsonObject,
            ),
        )
    }

    @Test
    fun theTopicsAreRenamedMergedAndDeletedLikeTheTypeScriptCoreDoes() {
        val steps = practiceScenario("topics").getValue("run").jsonArray
        val replay = replay("topics", "practice", "study", steps)
        keepForTheElectronCore("topics-run", replay, topicsOf(steps.last { "rows" in it.jsonObject }.jsonObject))
    }

    @Test
    fun workspacesAreCreatedRenamedAndDeletedLikeTheTypeScriptCoreDoes() {
        val steps = practiceScenario("workspaces").getValue("run").jsonArray
        val replay = replay("workspaces", "practice", "study", steps)
        keepForTheElectronCore(
            "workspaces-run",
            replay,
            workspacesOf(
                steps.last {
                    "rows" in it.jsonObject
                }.jsonObject,
            ),
        )
    }
}
