/*
 * Filename: FsrsParityTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.fsrs

import com.luk3rr.mind.core.contract.readFixture
import com.luk3rr.mind.core.study.CardSchedule
import com.luk3rr.mind.core.study.Rating
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Kotlin port against the vectors the TypeScript scheduler produced (fuzz off). */
class FsrsParityTest {
    private val vectors = Json.parseToJsonElement(readFixture("fsrs/vectors.json")).jsonObject

    private fun scheduler(name: String): FsrsScheduler {
        val set = vectors.getValue("params").jsonObject.getValue(name).jsonObject
        val options = set.getValue("options").jsonObject
        val defaults = FsrsParameters()
        return FsrsScheduler(
            FsrsParameters(
                requestRetention = set.getValue("desiredRetention").jsonPrimitive.double,
                enableFuzz = set.getValue("enableFuzz").jsonPrimitive.boolean,
                maximumInterval = options["maximumInterval"]?.jsonPrimitive?.int ?: defaults.maximumInterval,
                learningSteps = options["learningSteps"]?.jsonArray?.map { it.jsonPrimitive.content }
                    ?: defaults.learningSteps,
                relearningSteps = options["relearningSteps"]?.jsonArray?.map { it.jsonPrimitive.content }
                    ?: defaults.relearningSteps,
            ),
        )
    }

    private fun schedule(element: JsonElement): CardSchedule? = if (element is JsonNull) {
        null
    } else {
        val obj: JsonObject = element.jsonObject
        CardSchedule(
            fsrsJson = obj.getValue("fsrsJson").jsonPrimitive.content,
            due = obj.getValue("due").jsonPrimitive.content,
            state = obj.getValue("state").jsonPrimitive.int,
            reps = obj.getValue("reps").jsonPrimitive.int,
            lapses = obj.getValue("lapses").jsonPrimitive.int,
        )
    }

    @Test
    fun everyVectorMatchesTheTypeScriptScheduler() {
        val cases = vectors.getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.size >= 45)
        assertTrue(cases.any { it.getValue("params").jsonPrimitive.content == "fuzz-default" })
        for (case in cases) {
            val id = case.getValue("id").jsonPrimitive.content
            val scheduler = scheduler(case.getValue("params").jsonPrimitive.content)
            val now = Iso.parse(case.getValue("now").jsonPrimitive.content)
            val before = schedule(case.getValue("before"))
            val expected = checkNotNull(schedule(case.getValue("after")))
            val actual = scheduler.review(before, Rating.of(case.getValue("rating").jsonPrimitive.int), now)
            assertEquals(expected, actual, "case $id")
            val previews = case.getValue("previews").jsonObject
            val preview = scheduler.preview(before, now)
            for (rating in Rating.entries) {
                assertEquals(
                    previews.getValue(rating.value.toString()).jsonPrimitive.content.toLong(),
                    preview.getValue(rating),
                    "preview ${rating.value} of case $id",
                )
            }
        }
    }

    @Test
    fun readingAndWritingTheStoredJsonKeepsTheText() {
        for (case in vectors.getValue("cases").jsonArray.map { it.jsonObject }) {
            for (key in listOf("before", "after")) {
                val schedule = schedule(case.getValue(key)) ?: continue
                assertEquals(schedule.fsrsJson, FsrsCardJson.serialize(FsrsCardJson.parse(schedule.fsrsJson)))
            }
        }
    }
}
