/*
 * Filename: PracticeScenarioTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test

private fun practiceScenario(name: String): JsonObject =
    Json.parseToJsonElement(fixtureText("practice/$name.json")).jsonObject

/** Keeps the copy the replay wrote where `scripts/parity/reopen.ts` can open it with the TypeScript core. */
private fun keepForTheElectronCore(name: String, replay: ScenarioReplay, last: JsonObject) {
    replay.close()
    val target = File(checkNotNull(System.getProperty("mind.reopenDir")) { "mind.reopenDir is not set" }, name)
    target.deleteRecursively()
    replay.dir.copyRecursively(target)
    val attempts =
        last.getValue("rows").jsonObject.getValue("attempts").jsonArray.map { row ->
            val fields = row.jsonObject
            JsonObject(
                fields.filterKeys { it != "id" && it != "seconds" } +
                    ("correct" to JsonPrimitive(fields.getValue("correct").jsonPrimitive.content == "1")),
            )
        }
    File(target, "expected.json").writeText(
        buildJsonObject {
            put("workspaceFolder", JsonPrimitive("study"))
            put("cardState", JsonArray(emptyList()))
            put("reviewLog", JsonArray(emptyList()))
            put("attempts", JsonArray(attempts))
        }.toString(),
    )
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
        keepForTheElectronCore("practice-answer", replay, steps.last { "rows" in it.jsonObject }.jsonObject)
    }

    @Test
    fun theSettingsOfThePracticesAreCheckedAndSavedLikeTheTypeScriptCoreDoes() {
        replay("settings", "practice", "study", practice.getValue("settings").jsonArray).close()
    }
}
