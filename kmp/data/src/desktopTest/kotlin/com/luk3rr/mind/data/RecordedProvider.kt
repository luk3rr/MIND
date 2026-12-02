/*
 * Filename: RecordedProvider.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.Completion
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.Message
import com.luk3rr.mind.core.llm.Usage
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private class Recorded(val entry: JsonObject) {
    fun text(key: String) = entry.getValue(key).jsonPrimitive.content

    val messages = entry.getValue("messages").jsonArray.map {
        Message(
            it.jsonObject.getValue("role").jsonPrimitive.content,
            it.jsonObject.getValue("content").jsonPrimitive.content,
        )
    }
}

/**
 * Answers each question with what the TypeScript core got for exactly the same one, so a prompt that differs in a
 * single character finds no answer. The analysis of materials goes to [others].
 */
internal class RecordedProvider(calls: JsonArray, private val others: LlmProvider = ScriptedProvider()) :
    LlmProvider {
    override val name = "fake"
    override val requiresConsent = false
    private val pending = calls.map { Recorded(it.jsonObject) }.toMutableList()

    /** The questions nothing was recorded for, and what was recorded closest to each. */
    val unmatched = mutableListOf<String>()

    val unused get() = pending.size

    private fun explain(schemaName: String, messages: List<Message>): String {
        val expected = pending.firstOrNull { it.text("schemaName") == schemaName }?.messages
            ?: return "no $schemaName left"
        val pairs = expected.zip(messages).firstOrNull { it.first != it.second } ?: return "different count of messages"
        val (wanted, sent) = pairs.first.content to pairs.second.content
        val at = wanted.commonPrefixWith(sent).length
        val (before, after) = wanted.drop(at).take(CONTEXT) to sent.drop(at).take(CONTEXT)
        return "$schemaName differs at $at: expected «$before» sent «$after»"
    }

    override suspend fun <T> complete(
        messages: List<Message>,
        schema: JsonObject,
        options: CompleteOptions,
        parse: (JsonElement) -> T,
    ): Completion<T> {
        if (options.schemaName == "ClassifyBatch") return others.complete(messages, schema, options, parse)
        val found = pending.firstOrNull {
            it.text("schemaName") == options.schemaName && it.text("model") == options.model && it.messages == messages
        }
        if (found == null) {
            unmatched += explain(options.schemaName, messages)
            throw LlmException(ErrorCode.PROVIDER_ERROR, "nothing recorded for this question")
        }
        pending.remove(found)
        found.entry["error"]?.jsonObject?.let {
            throw LlmException(
                ErrorCode.valueOf(it.getValue("code").jsonPrimitive.content),
                it.getValue("message").jsonPrimitive.content,
            )
        }
        return Completion(parse(found.entry.getValue("answer")), Usage(PROMPT_TOKENS, COMPLETION_TOKENS, null))
    }

    private companion object {
        const val PROMPT_TOKENS = 10
        const val COMPLETION_TOKENS = 5
        const val CONTEXT = 120
    }
}
