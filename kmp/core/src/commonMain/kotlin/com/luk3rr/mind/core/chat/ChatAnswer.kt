/*
 * Filename: chat/ChatAnswer.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.chat

import com.luk3rr.mind.core.generation.asFlag
import com.luk3rr.mind.core.generation.asInt
import com.luk3rr.mind.core.generation.asList
import com.luk3rr.mind.core.generation.asObject
import com.luk3rr.mind.core.generation.asText
import com.luk3rr.mind.core.generation.optional
import kotlinx.serialization.json.JsonElement

internal class Cited(val chunkId: Int, val quote: String)

internal class ChatAnswer(val supported: Boolean, val answer: String, val citations: List<Cited>)

/** The answer of the model; anything that does not follow the schema is refused. */
internal fun parseChatAnswer(json: JsonElement): ChatAnswer {
    val answer = json.asObject()
    val citations = answer["citations"].optional { it.asList() }.orEmpty().map {
        val citation = it.asObject()
        Cited(citation["chunk_id"].asInt(), citation["quote"].asText())
    }
    return ChatAnswer(answer["supported"].asFlag(), answer["answer"].asText(), citations)
}
