/*
 * Filename: ReviewScenarioTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlin.test.Test

private fun reviewScenario(name: String): JsonArray =
    Json.parseToJsonElement(fixtureText("review/$name.json")).jsonArray

/** Replays the recorded review scenarios over a copy of the review workspace. */
class ReviewScenarioTest {
    @Test
    fun theRunsAndItemsAreReadAsRecorded() {
        replay("reading", "review", "study", reviewScenario("reading")).close()
    }

    @Test
    fun decidingChangesTheItemsAndTheCountersAsRecorded() {
        replay("deciding", "review", "study", reviewScenario("deciding")).close()
    }

    @Test
    fun editingWritesTheSamePayloadAndTopicAsRecorded() {
        replay("editing", "review", "study", reviewScenario("editing")).close()
    }

    @Test
    fun itemsWrittenByHandAndSourcesPlacedAsRecorded() {
        replay("authoring", "review", "study", reviewScenario("authoring")).close()
    }

    @Test
    fun aStoredPictureIsReadCountedAndSweptAsRecorded() {
        replay("images", "review", "study", reviewScenario("images")).close()
    }

    @Test
    fun picturesOnItemsAreCheckedAndKeptAsRecorded() {
        replay("pictures", "review", "study", reviewScenario("pictures")).close()
    }

    @Test
    fun bulkActionsChangeTheSameItemsAsRecorded() {
        replay("bulk", "review", "study", reviewScenario("bulk")).close()
    }
}
