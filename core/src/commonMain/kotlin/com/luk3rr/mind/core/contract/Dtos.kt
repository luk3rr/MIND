/*
 * Filename: Dtos.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** `workspace:list` input: no fields. */
@Serializable
class WorkspaceListInput

/** A workspace as `workspace:list` answers it. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class WorkspaceInfo(
    val id: Int,
    val name: String,
    val createdAt: String,
    /** When it was archived; `null` for one in use. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val archivedAt: String? = null,
) {
    init {
        require(id >= 1) { "workspace id starts at 1" }
    }
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class WorkspaceList(
    val workspaces: List<WorkspaceInfo>,
    /** The archived ones: out of the lists, with everything they have kept. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val archived: List<WorkspaceInfo> = emptyList(),
) {
    /** Every workspace on this device, for what still leads into an archived one. */
    fun all(): List<WorkspaceInfo> = workspaces + archived
}

/** `items:list` input. */
@Serializable
data class ItemsListInput(val workspaceId: Int) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
    }
}

/** One row of the item catalog. */
@Serializable
data class ItemInfo(
    val id: Int,
    val kind: String,
    val subtype: String,
    val front: String,
    val back: String,
    val status: String,
    val topicId: Int?,
    val topic: String?,
    val materialId: Int?,
    val material: String?,
    val edited: Boolean,
    val createdAt: String,
    /** How the item came to be: generated, manual, reader, import or error_note. */
    val origin: String,
    val sourceTitle: String,
    val sourcePage: Int?,
    val hasPdf: Boolean,
)

@Serializable
data class ItemList(val items: List<ItemInfo>)

private const val MAX_EXTRA_NEW = 500

/** The group of cards a queue is limited to; every field is optional. */
@Serializable
data class StudyFilter(val topicId: Int? = null, val materialId: Int? = null, val subtype: String? = null) {
    init {
        require(topicId == null || topicId >= 1) { "topicId starts at 1" }
        require(materialId == null || materialId >= 1) { "materialId starts at 1" }
        require(subtype == null || subtype.length <= MAX_SUBTYPE) { "subtype is at most 40 characters" }
    }
}

/** Alternates the topics or the materials of the queue; `afterKey` is the group of the card shown before. */
@Serializable
data class MixRequest(val by: MixBy, val afterKey: String?) {
    init {
        require(afterKey == null || afterKey.length <= MAX_MIX_KEY) { "afterKey is at most 40 characters" }
    }
}

@Serializable
enum class MixBy {
    @SerialName("topic")
    TOPIC,

    @SerialName("material")
    MATERIAL,
}

private const val MAX_SUBTYPE = 40
private const val MAX_MIX_KEY = 40

/** `study:next` input. */
@Serializable
data class StudyNextInput(
    val workspaceId: Int,
    val filter: StudyFilter? = null,
    val extraNew: Int? = null,
    val early: Boolean? = null,
    val mix: MixRequest? = null,
    val itemId: Int? = null,
) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(extraNew == null || extraNew in 0..MAX_EXTRA_NEW) { "extraNew is 0 to 500" }
        require(itemId == null || itemId >= 1) { "itemId starts at 1" }
    }
}

/** A piece of card text; `hit` marks the part that matches the search or the cited quote. */
@Serializable
data class Piece(val text: String, val hit: Boolean)

/** The time until the card comes back, per rating, as text ("10 min", "2 d"). */
@Serializable
data class Previews(
    @SerialName("1") val again: String,
    @SerialName("2") val hard: String,
    @SerialName("3") val good: String,
    @SerialName("4") val easy: String,
)

@Serializable
data class CardView(
    val itemId: Int,
    val subtype: String,
    val topic: String?,
    val sourceTitle: String,
    val sourcePage: Int?,
    val pdfSource: JsonElement? = null,
    val isNew: Boolean,
    val front: List<Piece>,
    val back: List<Piece>,
    val images: JsonObject? = null,
    val previews: Previews,
)

@Serializable
data class StudyCounts(
    val learning: Int,
    val review: Int,
    val newAvailable: Int,
    /** Unseen cards held back today by the daily limit of new cards. */
    val newWaiting: Int,
    val reviewedToday: Int,
    val newStudiedToday: Int,
    val toStudy: Int,
)

@Serializable
data class Waiting(val count: Int, val due: String)

@Serializable
data class StudyNextOutput(val card: CardView?, val counts: StudyCounts, val waiting: Waiting?, val mixKey: String?)
