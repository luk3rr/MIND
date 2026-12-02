/*
 * Filename: ScriptedProvider.kt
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
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Answers like the scripted provider of the TypeScript core (`AssistCard`, `AssistQuestion`), offline. */
internal class ScriptedProvider : LlmProvider {
    override val name = "fake"
    override val requiresConsent = false
    val calls = mutableListOf<List<Message>>()

    private fun card(prompt: String): JsonElement {
        val match = Regex("Item:\\n\"\"\"\\nfront: ([\\s\\S]*?)\\nback: ([\\s\\S]*?)\\n\"\"\"\\s*$").find(prompt)
        return buildJsonObject {
            put("front", (match?.groupValues?.get(1) ?: "") + " (revisado)")
            put("back", match?.groupValues?.get(2) ?: "")
        }
    }

    private fun question(prompt: String): JsonElement {
        val block = Regex("Item:\\n\"\"\"\\n([\\s\\S]*?)\\n\"\"\"\\s*$").find(prompt)?.groupValues?.get(1) ?: ""
        val lines = block.split("\n")

        fun field(name: String) = lines.firstOrNull { it.startsWith("$name: ") }?.drop(name.length + 2) ?: ""
        val option = Regex("^([A-E])\\) (.*) \\[why: (.*)]$")
        return buildJsonObject {
            put("statement", field("statement") + " (revisado)")
            put(
                "options",
                buildJsonArray {
                    lines.mapNotNull { option.find(it) }.forEach { m ->
                        add(
                            buildJsonObject {
                                put("key", m.groupValues[1])
                                put("text", m.groupValues[2])
                                put("why", m.groupValues[3])
                            },
                        )
                    }
                },
            )
            put("answer", field("answer"))
            put("explanation", field("explanation"))
        }
    }

    /** Like `classifyAnswer` of `scripts/parity/analysis.ts`; the first scenarios answer every excerpt a concept. */
    private fun classify(prompt: String): JsonElement {
        val number = Regex("Window (\\d+) of").find(prompt)?.groupValues?.get(1)?.toInt() ?: 1
        val excerpts = Regex("\\[excerpt \\d+\\]\\n([\\s\\S]*?)(?=\\n\\n\\[excerpt \\d+\\]\\n|$)")
            .findAll(prompt).map { it.groupValues[1] }.toList()
        if (excerpts.any { " FALHA " in it }) {
            throw LlmException(ErrorCode.PROVIDER_ERROR, "O provedor não respondeu: HTTP 503.")
        }
        fun entry(index: Int, role: String, starts: Boolean) = buildJsonObject {
            put("index", index)
            put("role", role)
            put("starts_unit", starts)
        }
        return buildJsonObject {
            put("subject", if (number == 1) "  Biologia:\n   células  " else "ignorada")
            put(
                "chunks",
                buildJsonArray {
                    excerpts.forEachIndexed { index, text ->
                        add(entry(index, ROLES[text.length % ROLES.size], text.length % 3 != 0))
                    }
                    if (excerpts.any { " ESTRANHO " in it }) {
                        add(entry(OUT_OF_WINDOW, "other", true))
                        add(entry(0, "other", true))
                    }
                },
            )
        }
    }

    override suspend fun <T> complete(
        messages: List<Message>,
        schema: JsonObject,
        options: CompleteOptions,
        parse: (JsonElement) -> T,
    ): Completion<T> {
        calls += messages
        val prompt = messages.last().content
        val answer = when (options.schemaName) {
            "AssistCard" -> card(prompt)
            "AssistQuestion" -> question(prompt)
            "ClassifyBatch" -> classify(prompt)
            else -> throw LlmException(ErrorCode.PROVIDER_ERROR, "No scripted response for ${options.schemaName}.")
        }
        return Completion(parse(answer), Usage(PROMPT_TOKENS, COMPLETION_TOKENS, null))
    }

    private companion object {
        const val PROMPT_TOKENS = 10
        const val OUT_OF_WINDOW = 99
        val ROLES = listOf("concept", "example", "exam_question", "motivating_text", "commentary", "other")
        const val COMPLETION_TOKENS = 5
    }
}
