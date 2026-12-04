/*
 * Filename: GenerationRulesTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.contract.readFixture
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals

private val unicode = object : TextNormalizer {
    override fun nfkc(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC)

    override fun nfd(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD)
}

/** The pure rules of the generation give what the TypeScript core gives for the same input. */
class GenerationRulesTest {
    private val rules = Json.parseToJsonElement(readFixture("generation/rules.json")).jsonObject

    private fun cases(name: String) = rules.getValue(name).jsonArray.map { it.jsonObject }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun JsonElement.number() = if (this is JsonNull) null else jsonPrimitive.doubleOrNull

    @Test
    fun theSchemasOfTheAnswersAreTheSame() {
        val schemas = rules.getValue("schemas").jsonObject
        assertEquals(schemas["CardBatch"], CARD_BATCH_SCHEMA)
        assertEquals(schemas["QuestionBatch"], QUESTION_BATCH_SCHEMA)
        assertEquals(schemas["JudgeBatch"], JUDGE_BATCH_SCHEMA)
        assertEquals(schemas["RelevanceBatch"], RELEVANCE_BATCH_SCHEMA)
    }

    @Test
    fun expressionsAreComputedTheSame() {
        for (case in cases("evaluate")) {
            assertEquals(case.getValue("value").number(), evaluate(case.text("text")), case.text("text"))
        }
    }

    @Test
    fun theNumbersOfATextAreReadTheSame() {
        for (case in cases("numbers")) {
            val expected = case.getValue("values").jsonArray.map { it.jsonPrimitive.double }
            assertEquals(expected, numbersIn(case.text("text")), case.text("text"))
        }
    }

    @Test
    fun numbersAreRoundedAndWrittenTheSame() {
        for (case in cases("format")) {
            val value = case.getValue("value").jsonPrimitive.double
            val decimals = case.getValue("decimals").jsonPrimitive.int
            assertEquals(case.text("text"), formatNumber(value, decimals), "$value, $decimals")
            // JSON has no negative zero, so both sides drop its sign.
            val fixed = case.getValue("fixed").jsonPrimitive.double
            assertEquals(fixed + 0.0, roundedTo(value, decimals) + 0.0, "$value, $decimals")
        }
    }

    @Test
    fun textsThatLeanOnTheSourceAreTheSame() {
        for (case in cases("dependsOnSource")) {
            val text = case.text("text")
            assertEquals(case.getValue("front").jsonPrimitive.boolean, dependsOnSource(text, unicode, true), text)
            assertEquals(case.getValue("statement").jsonPrimitive.boolean, dependsOnSource(text, unicode), text)
        }
    }

    @Test
    fun theWordsOfATopicAreTheSame() {
        for (case in cases("topicWords")) {
            val expected = case.getValue("words").jsonArray.map { it.jsonPrimitive.content }
            assertEquals(expected, topicWords(case.text("text"), unicode), case.text("text"))
        }
    }
}
