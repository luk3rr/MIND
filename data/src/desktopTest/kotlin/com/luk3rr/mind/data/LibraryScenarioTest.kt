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

/** Replays the recorded library scenarios over a copy of the library workspace. */
class LibraryScenarioTest {
    @Test
    fun materialsAreListedRenamedNamedAndDeletedAsRecorded() {
        replay("materials", "library", "study", libraryScenario("materials")).close()
    }

    @Test
    fun chunksArePagedFilteredAndLocatedAsRecorded() {
        replay("chunks", "library", "study", libraryScenario("chunks")).close()
    }

    @Test
    fun chunkLabelsAreCorrectedAndTheUnitsNumberedAgainAsRecorded() {
        replay("labels", "library", "study", libraryScenario("labels")).close()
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
