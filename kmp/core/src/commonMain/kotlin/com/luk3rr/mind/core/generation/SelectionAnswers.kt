/*
 * Filename: generation/SelectionAnswers.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import com.luk3rr.mind.core.text.trimJs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject

// The answers asked of the model for a passage, with the JSON Schemas the TypeScript core derives.

internal val SELECTION_CARD_SCHEMA by lazy {
    Json.parseToJsonElement(
        "{\"\$schema\":\"https://json-schema.org/draft/2020-12/schema\",\"type\":\"object\",\"properties\":{" +
            "\"cards\":{\"type\":\"array\",\"items\":{\"type\":\"object\",\"properties\":{\"subtype\":{" +
            "\"type\":\"string\",\"enum\":[\"qa\",\"cloze\",\"compare\",\"true_false\"]},\"front\":{" +
            "\"type\":\"string\"},\"back\":{\"type\":\"string\"},\"topic\":{\"type\":[\"string\",\"null\"]}," +
            "\"quote\":{\"type\":\"string\"}},\"required\":[\"subtype\",\"front\",\"back\",\"quote\"]," +
            "\"additionalProperties\":false}}},\"required\":[\"cards\"],\"additionalProperties\":false}",
    ).jsonObject
}

internal val SELECTION_QUESTION_SCHEMA by lazy {
    Json.parseToJsonElement(
        "{\"\$schema\":\"https://json-schema.org/draft/2020-12/schema\",\"type\":\"object\",\"properties\":{" +
            "\"questions\":{\"type\":\"array\",\"items\":{\"type\":\"object\",\"properties\":{\"subtype\":{" +
            "\"type\":\"string\",\"enum\":[\"certo_errado\",\"multiple_choice\"]},\"statement\":{" +
            "\"type\":\"string\"},\"options\":{\"default\":[],\"type\":\"array\",\"items\":{\"type\":\"object\"," +
            "\"properties\":{\"key\":{\"type\":\"string\",\"description\":\"\\\"A\\\", \\\"B\\\", ... in order " +
            "(multiple choice only).\"},\"text\":{\"type\":\"string\"},\"why\":{\"type\":\"string\"," +
            "\"description\":\"Why this option is right or wrong.\"}},\"required\":[\"key\",\"text\",\"why\"]," +
            "\"additionalProperties\":false}},\"answer\":{\"type\":\"string\"},\"explanation\":{" +
            "\"type\":\"string\"},\"topic\":{\"type\":[\"string\",\"null\"]},\"quote\":{\"type\":\"string\"}}," +
            "\"required\":[\"subtype\",\"statement\",\"options\",\"answer\",\"explanation\",\"quote\"]," +
            "\"additionalProperties\":false}}},\"required\":[\"questions\"],\"additionalProperties\":false}",
    ).jsonObject
}

/** One item the model wrote from a passage; [draft] is `null` when it is longer than an item may be. */
internal class SelectionProposal(val draft: ItemDraft?, val topic: String?, val quote: String)

private fun bounded(build: () -> ItemDraft): ItemDraft? = try {
    build()
} catch (_: IllegalArgumentException) {
    null
}

private fun cardProposal(json: JsonElement): SelectionProposal {
    val fields = json.asObject()
    val subtype = CardSubtype.valueOf(fields.choice("subtype", CARD_SUBTYPES).uppercase())
    val front = trimJs(fields["front"].asText())
    val back = trimJs(fields["back"].asText())
    return SelectionProposal(
        bounded { CardDraft(subtype, front, back) },
        fields["topic"].optional { it.asText() },
        fields["quote"].asText(),
    )
}

private fun optionOf(json: JsonElement): FeedbackOption {
    val fields = json.asObject()
    return FeedbackOption(fields["key"].asText(), fields["text"].asText(), fields["why"].asText())
}

private fun questionProposal(json: JsonElement): SelectionProposal {
    val fields = json.asObject()
    val shape = fields.choice("subtype", listOf("certo_errado", "multiple_choice"))
    val subtype = QuestionSubtype.valueOf(shape.uppercase())
    val statement = trimJs(fields["statement"].asText())
    val options = fields["options"]?.asList()?.map(::optionOf).orEmpty()
    val answer = fields["answer"].asText()
    val explanation = trimJs(fields["explanation"].asText())
    // A true or false claim keeps no alternatives, even when the model sends some.
    val kept = if (subtype == QuestionSubtype.CERTO_ERRADO) emptyList() else options
    return SelectionProposal(
        bounded { QuestionDraft(subtype, statement, kept, answer, explanation) },
        fields["topic"].optional { it.asText() },
        fields["quote"].asText(),
    )
}

internal fun parseSelectionCards(json: JsonElement): List<SelectionProposal> =
    json.asObject()["cards"].asList().map(::cardProposal)

internal fun parseSelectionQuestions(json: JsonElement): List<SelectionProposal> =
    json.asObject()["questions"].asList().map(::questionProposal)
