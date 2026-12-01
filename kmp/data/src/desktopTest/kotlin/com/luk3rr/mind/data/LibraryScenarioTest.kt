/*
 * Filename: LibraryScenarioTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test

private fun libraryScenario(name: String): JsonArray =
    Json.parseToJsonElement(fixtureText("library/$name.json")).jsonArray

/** Keeps the copy the replay wrote where `scripts/parity/reopen.ts` can open it with the TypeScript core. */
internal fun keepForTheElectronCore(name: String, replay: ScenarioReplay) {
    replay.close()
    val target = File(checkNotNull(System.getProperty("mind.reopenDir")) { "mind.reopenDir is not set" }, name)
    target.deleteRecursively()
    replay.dir.copyRecursively(target)
    File(target, "expected.json").writeText(
        JsonObject(
            mapOf(
                "workspaceFolder" to kotlinx.serialization.json.JsonPrimitive("study"),
                "cardState" to JsonArray(emptyList()),
                "reviewLog" to JsonArray(emptyList()),
            ),
        ).toString(),
    )
}

/** Replays the library scenarios the TypeScript core recorded over a copy of the library workspace. */
class LibraryScenarioTest {
    @Test
    fun materialsAreListedRenamedNamedAndDeletedLikeTheTypeScriptCoreDoes() {
        val replay = replay("materials", "library", "study", libraryScenario("materials"))
        keepForTheElectronCore("library-materials", replay)
    }

    @Test
    fun chunksArePagedFilteredAndLocatedLikeTheTypeScriptCoreDoes() {
        replay("chunks", "library", "study", libraryScenario("chunks")).close()
    }

    @Test
    fun chunkLabelsAreCorrectedAndTheUnitsNumberedAgainLikeTheTypeScriptCoreDoes() {
        val replay = replay("labels", "library", "study", libraryScenario("labels"))
        keepForTheElectronCore("library-labels", replay)
    }

    @Test
    fun theSearchFindsTheSameChunksInTheSameOrderWithTheSameScores() {
        replay("search", "library", "study", libraryScenario("search")).close()
    }

    @Test
    fun theLastStepOfEveryScenarioHasRowsToCheck() {
        for (name in listOf("materials", "labels")) {
            check(
                libraryScenario(name).any {
                    "rows" in it.jsonObject &&
                        it.jsonObject.getValue("ok").jsonPrimitive.content == "true"
                },
            )
        }
    }
}
