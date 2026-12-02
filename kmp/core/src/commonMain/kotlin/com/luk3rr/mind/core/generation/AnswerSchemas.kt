/*
 * Filename: generation/AnswerSchemas.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

// The JSON Schemas of the answers asked of the model, as the TypeScript core derives them.

private fun schema(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

internal val CARD_BATCH_SCHEMA: JsonObject by lazy {
    schema(
        "{\"\$schema\":\"https://json-schema.org/draft/2020-12/schema\",\"type\":\"object\",\"properties\":{" +
            "\"cards\":{\"type\":\"array\",\"items\":{\"type\":\"object\",\"properties\":{\"subtype\":{" +
            "\"type\":\"string\",\"enum\":[\"qa\",\"cloze\",\"compare\",\"true_false\"]},\"front\":{" +
            "\"type\":\"string\"},\"back\":{\"type\":\"string\"},\"topic\":{\"description\":\"Short topic label," +
            " up to 5 words.\",\"type\":[\"string\",\"null\"]},\"source\":{\"type\":\"object\",\"properties\":{" +
            "\"chunk_id\":{\"type\":\"integer\",\"minimum\":-9007199254740991,\"maximum\":9007199254740991," +
            "\"description\":\"Id of the excerpt that supports the card.\"},\"quote\":{\"type\":\"string\"," +
            "\"description\":\"Text copied verbatim from that excerpt.\"}},\"required\":[\"chunk_id\",\"quote\"]" +
            ",\"additionalProperties\":false}},\"required\":[\"subtype\",\"front\",\"back\",\"source\"]" +
            ",\"additionalProperties\":false}}},\"required\":[\"cards\"],\"additionalProperties\":false}",
    )
}

internal val QUESTION_BATCH_SCHEMA: JsonObject by lazy {
    schema(
        "{\"\$schema\":\"https://json-schema.org/draft/2020-12/schema\",\"type\":\"object\",\"properties\":{" +
            "\"questions\":{\"type\":\"array\",\"items\":{\"type\":\"object\",\"properties\":{\"subtype\":{" +
            "\"type\":\"string\",\"enum\":[\"certo_errado\",\"multiple_choice\"]},\"statement\":{\"type\":\"stri" +
            "ng\"},\"options\":{\"default\":[],\"description\":\"Leave empty for certo_errado.\",\"type\":\"arra" +
            "y\",\"items\":{\"type\":\"object\",\"properties\":{\"key\":{\"type\":\"string\",\"description" +
            "\":\"\\\"A\\\", \\\"B\\\", ... in order (multiple choice only).\"},\"text\":{\"type\":\"string\"}" +
            ",\"why\":{\"type\":\"string\",\"description\":\"Why this option is right or wrong.\"},\"value\":{" +
            "\"description\":\"Calculation questions only: the number this option states.\",\"type\":[\"number\"," +
            "\"null\"]}},\"required\":[\"key\",\"text\",\"why\"],\"additionalProperties\":false}},\"answer\":{" +
            "\"type\":\"string\",\"description\":\"\\\"C\\\" or \\\"E\\\" for certo_errado, an option key " +
            "otherwise.\"},\"explanation\":{\"type\":\"string\",\"description\":\"Short comment that justifies " +
            "the answer.\"},\"topic\":{\"description\":\"Short topic label, up to 5 words.\",\"type\":[" +
            "\"string\",\"null\"]},\"calculation\":{\"description\":\"Calculation questions only.\",\"anyOf\":[" +
            "{\"type\":\"object\",\"properties\":{\"expression\":{\"type\":\"string\",\"description\":\"Arithmeti" +
            "c that gives the answer, numbers only.\"},\"decimals\":{\"type\":\"integer\",\"minimum\":0," +
            "\"maximum\":6,\"description\":\"Decimal places of the answer.\"},\"unit\":{\"description\":\"Unit " +
            "of the answer, such as \\\"R\$\\\" or \\\"%\\\".\",\"type\":[\"string\",\"null\"]}},\"required\":[" +
            "\"expression\",\"decimals\"],\"additionalProperties\":false},{\"type\":\"null\"}]},\"source\":{" +
            "\"type\":\"object\",\"properties\":{\"chunk_id\":{\"type\":\"integer\",\"minimum\":-9007199254740" +
            "991,\"maximum\":9007199254740991,\"description\":\"Id of the excerpt that supports the card.\"}" +
            ",\"quote\":{\"type\":\"string\",\"description\":\"Text copied verbatim from that excerpt.\"}}," +
            "\"required\":[\"chunk_id\",\"quote\"],\"additionalProperties\":false}},\"required\":[\"subtype\"," +
            "\"statement\",\"options\",\"answer\",\"explanation\",\"source\"],\"additionalProperties\":false}}}" +
            ",\"required\":[\"questions\"],\"additionalProperties\":false}",
    )
}

internal val JUDGE_BATCH_SCHEMA: JsonObject by lazy {
    schema(
        "{\"\$schema\":\"https://json-schema.org/draft/2020-12/schema\",\"type\":\"object\",\"properties\":{" +
            "\"verdicts\":{\"type\":\"array\",\"items\":{\"type\":\"object\",\"properties\":{\"index\":{" +
            "\"type\":\"integer\",\"minimum\":-9007199254740991,\"maximum\":9007199254740991,\"description" +
            "\":\"Position of the question in the list, starting at 0.\"},\"supported\":{\"type\":\"boolean\"}" +
            ",\"reason\":{\"default\":\"\",\"type\":\"string\"}},\"required\":[\"index\",\"supported\"," +
            "\"reason\"],\"additionalProperties\":false}}},\"required\":[\"verdicts\"],\"additionalProperties\":" +
            "false}",
    )
}

internal val RELEVANCE_BATCH_SCHEMA: JsonObject by lazy {
    schema(
        "{\"\$schema\":\"https://json-schema.org/draft/2020-12/schema\",\"type\":\"object\",\"properties\":{" +
            "\"verdicts\":{\"type\":\"array\",\"items\":{\"type\":\"object\",\"properties\":{\"index\":{" +
            "\"type\":\"integer\",\"minimum\":-9007199254740991,\"maximum\":9007199254740991,\"description" +
            "\":\"Number of the card, as given.\"},\"in_scope\":{\"type\":\"boolean\",\"description\":\"True " +
            "only when the card teaches the subject of the material.\"},\"reason\":{\"type\":\"string\"," +
            "\"description\":\"Short reason.\"}},\"required\":[\"index\",\"in_scope\",\"reason\"],\"additional" +
            "Properties\":false}}},\"required\":[\"verdicts\"],\"additionalProperties\":false}",
    )
}
