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

/** Replays the review scenarios the TypeScript core recorded over a copy of the review workspace. */
class ReviewScenarioTest {
    @Test
    fun theRunsAndItemsAreReadLikeTheTypeScriptCoreDoes() {
        replay("reading", "review", "study", reviewScenario("reading")).close()
    }

    @Test
    fun decidingChangesTheItemsAndTheCountersLikeTheTypeScriptCoreDoes() {
        keepForTheElectronCore("review-deciding", replay("deciding", "review", "study", reviewScenario("deciding")))
    }

    @Test
    fun editingWritesTheSamePayloadAndTopicLikeTheTypeScriptCoreDoes() {
        keepForTheElectronCore("review-editing", replay("editing", "review", "study", reviewScenario("editing")))
    }

    @Test
    fun itemsWrittenByHandAndSourcesPlacedLikeTheTypeScriptCoreDoes() {
        keepForTheElectronCore("review-authoring", replay("authoring", "review", "study", reviewScenario("authoring")))
    }

    @Test
    fun aStoredPictureIsReadCountedAndSweptLikeTheTypeScriptCoreDoes() {
        keepForTheElectronCore("review-images", replay("images", "review", "study", reviewScenario("images")))
    }

    @Test
    fun picturesOnItemsAreCheckedAndKeptLikeTheTypeScriptCoreDoes() {
        keepForTheElectronCore("review-pictures", replay("pictures", "review", "study", reviewScenario("pictures")))
    }

    @Test
    fun bulkActionsChangeTheSameItemsLikeTheTypeScriptCoreDoes() {
        keepForTheElectronCore("review-bulk", replay("bulk", "review", "study", reviewScenario("bulk")))
    }
}
