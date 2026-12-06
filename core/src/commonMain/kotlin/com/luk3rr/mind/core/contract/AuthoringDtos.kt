/*
 * Filename: contract/AuthoringDtos.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import com.luk3rr.mind.core.images.validImages
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.json.JsonElement

private const val MAX_TEXT = 5000
private const val MAX_OPTION_TEXT = 2000
private const val MAX_OPTIONS = 5
private const val MAX_KEY = 2
private const val MAX_TOPIC = 200
private const val MAX_QUOTE = 2000
private const val MAX_SOURCE_TEXT = 8000

private fun positive(value: Int, name: String) = require(value >= 1) { "$name starts at 1" }

@Serializable
enum class CardSubtype {
    @SerialName("qa")
    QA,

    @SerialName("cloze")
    CLOZE,

    @SerialName("compare")
    COMPARE,

    @SerialName("true_false")
    TRUE_FALSE,
}

@Serializable
enum class QuestionSubtype {
    @SerialName("certo_errado")
    CERTO_ERRADO,

    @SerialName("multiple_choice")
    MULTIPLE_CHOICE,
}

/**
 * An item written by hand; [images] are the pictures of its fields, already stored with `image:put`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("kind")
sealed interface ItemDraft {
    val images: JsonElement?
}

@Serializable
@SerialName("card")
data class CardDraft(
    val subtype: CardSubtype,
    val front: String,
    val back: String,
    override val images: JsonElement? = null,
) : ItemDraft {
    init {
        require(front.length <= MAX_TEXT && back.length <= MAX_TEXT) { "text is at most $MAX_TEXT characters" }
        require(validImages(images)) { "images are not valid" }
    }
}

@Serializable
@SerialName("question")
data class QuestionDraft(
    val subtype: QuestionSubtype,
    val statement: String,
    val options: List<FeedbackOption>,
    val answer: String,
    val explanation: String,
    override val images: JsonElement? = null,
) : ItemDraft {
    init {
        require(statement.length <= MAX_TEXT) { "statement is at most $MAX_TEXT characters" }
        require(options.size <= MAX_OPTIONS) { "at most $MAX_OPTIONS options" }
        require(
            options.all {
                it.key.length <= MAX_KEY && it.text.length <= MAX_OPTION_TEXT &&
                    it.why.length <= MAX_OPTION_TEXT
            },
        ) { "option too long" }
        require(answer.length <= MAX_KEY) { "answer is at most $MAX_KEY characters" }
        require(validImages(images)) { "images are not valid" }
        require(explanation.length <= MAX_OPTION_TEXT) { "explanation is at most $MAX_OPTION_TEXT characters" }
    }
}

/** Where an item that was not made by a generation comes from. */
@Serializable
enum class AuthoredOrigin {
    @SerialName("manual")
    MANUAL,

    @SerialName("reader")
    READER,
}

/**
 * The part of a material an item points to; [page] is `null` for materials with no pages. A quote taken from several
 * pages gives the first as [page] and the last as [lastPage].
 */
@Serializable
data class ItemSource(val materialId: Int, val page: Int?, val quote: String, val lastPage: Int? = null) {
    init {
        positive(materialId, "materialId")
        require(page == null || page >= 1) { "pages start at 1" }
        require(lastPage == null || (page != null && lastPage >= page)) { "the last page is not before the first" }
        require(quote.length in 1..MAX_QUOTE) { "quote is 1 to $MAX_QUOTE characters" }
    }
}

/** `items:create` input. */
@Serializable
data class CreateItemInput(
    val workspaceId: Int,
    val draft: ItemDraft,
    val topic: String? = null,
    val source: ItemSource? = null,
    val origin: AuthoredOrigin,
) {
    init {
        positive(workspaceId, "workspaceId")
        require(topic == null || topic.length <= MAX_TOPIC) { "topic is at most $MAX_TOPIC characters" }
    }
}

/** `items:create` answer; [sourceLinked] is `false` when there is no source or its quote was not placed. */
@Serializable
data class CreatedItem(val itemId: Int, val topicCreated: Boolean, val sourceLinked: Boolean)

/** `source:resolve` input; the text is looked for on [page] or, with [lastPage], on the pages from it to there. */
@Serializable
data class ResolveSourceInput(
    val workspaceId: Int,
    val materialId: Int,
    val page: Int?,
    val text: String,
    val lastPage: Int? = null,
) {
    init {
        positive(workspaceId, "workspaceId")
        positive(materialId, "materialId")
        require(page == null || page >= 1) { "pages start at 1" }
        require(lastPage == null || (page != null && lastPage >= page)) { "the last page is not before the first" }
        require(text.length in 1..MAX_SOURCE_TEXT) { "text is 1 to $MAX_SOURCE_TEXT characters" }
    }
}

@Serializable
enum class SourceMatch {
    @SerialName("full")
    FULL,

    @SerialName("partial")
    PARTIAL,

    @SerialName("none")
    NONE,
}

/** `source:resolve` answer: how much of the text is in the material and the quote an item would keep. */
@Serializable
data class ResolvedSource(val match: SourceMatch, val chunkId: Int?, val quote: String, val materialTitle: String)
