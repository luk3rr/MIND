/*
 * Filename: contract/LibraryDtos.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private const val MAX_TITLE = 1000
private const val MAX_SUBJECT_INPUT = 200
private const val MAX_QUERY = 500
private const val MAX_CHUNK_PAGE = 200
private const val MAX_HITS = 100

private fun positive(value: Int, name: String) = require(value >= 1) { "$name starts at 1" }

/** What a chunk of a material is, as the analysis (or the person) labelled it. */
@Serializable
enum class ChunkRole(val wire: String) {
    @SerialName("concept")
    CONCEPT("concept"),

    @SerialName("example")
    EXAMPLE("example"),

    @SerialName("exam_question")
    EXAM_QUESTION("exam_question"),

    @SerialName("motivating_text")
    MOTIVATING_TEXT("motivating_text"),

    @SerialName("commentary")
    COMMENTARY("commentary"),

    @SerialName("other")
    OTHER("other"),
}

@Serializable
enum class AnalysisState {
    @SerialName("none")
    NONE,

    @SerialName("analyzing")
    ANALYZING,

    @SerialName("done")
    DONE,

    @SerialName("failed")
    FAILED,

    @SerialName("paused")
    PAUSED,
}

/** The state of the analysis of a material; never stored, worked out from the job that ran it. */
@Serializable
data class AnalysisInfo(
    val state: AnalysisState,
    val progress: Double?,
    val errorCode: String?,
    val errorDetail: String?,
    val analyzedAt: String?,
)

@Serializable
enum class SubjectSource {
    @SerialName("informed")
    INFORMED,

    @SerialName("inferred")
    INFERRED,

    @SerialName("title")
    TITLE,
}

/** The subject the prompts name for a material. */
@Serializable
data class SubjectInfo(val value: String, val source: SubjectSource, val informed: String?, val inferred: String?)

/**
 * A material as the screens show it. [pretestEligible] is only in the answer of `material:list`; the other channels
 * leave it out (it stays `null`, which the contract treats like an absent field).
 */
@Serializable
data class MaterialView(
    val id: Int,
    val title: String,
    val kind: String,
    val filename: String,
    val status: String,
    val pageCount: Int?,
    val charCount: Int?,
    val ocrConfidence: Double?,
    val jobId: Int?,
    val errorCode: String?,
    val errorDetail: String?,
    val createdAt: String,
    val sourceUrl: String?,
    val subject: SubjectInfo,
    val analysis: AnalysisInfo,
    val progress: Double?,
    val chunkCount: Int,
    val pretestEligible: Int? = null,
    /** The tags of the material, in alphabetical order. */
    val tags: List<String> = emptyList(),
    /** The last page read of a PDF, inside its pages; `null` while it was never read. */
    val lastPage: Int? = null,
    /** Whether the PDF was read: set on reaching its last page, or by hand. Never set for what is not a PDF. */
    val read: Boolean = false,
)

/** The materials of a workspace and the tags in use (alphabetical, one spelling each). */
@Serializable
data class MaterialList(val materials: List<MaterialView>, val tags: List<String> = emptyList())

/** The materials of a workspace whose original file is not on this device (it may still be arriving). */
@Serializable
data class MissingOriginals(val materialIds: List<Int>)

private const val MAX_IDS = 1000
private const val MAX_TAGS_PER_CALL = 30

/** `material:tag` input: tags added to and taken away from every one of the materials. */
@Serializable
data class MaterialTagsInput(
    val workspaceId: Int,
    val ids: List<Int>,
    val add: List<String> = emptyList(),
    val remove: List<String> = emptyList(),
) {
    init {
        positive(workspaceId, "workspaceId")
        require(ids.size in 1..MAX_IDS) { "ids has 1 to $MAX_IDS materials" }
        ids.forEach { positive(it, "ids") }
        require(add.size <= MAX_TAGS_PER_CALL && remove.size <= MAX_TAGS_PER_CALL) { "too many tags" }
        (add + remove).forEach { require(it.length <= MAX_TITLE) { "a tag is at most $MAX_TITLE characters" } }
    }
}

/** `material:setRead` input: marks a PDF material as read, or as not read. */
@Serializable
data class MaterialReadInput(val workspaceId: Int, val id: Int, val read: Boolean) {
    init {
        positive(workspaceId, "workspaceId")
        positive(id, "id")
    }
}

/** `material:rename` input. */
@Serializable
data class MaterialRenameInput(val workspaceId: Int, val id: Int, val title: String) {
    init {
        positive(workspaceId, "workspaceId")
        positive(id, "id")
        require(title.length <= MAX_TITLE) { "title is at most $MAX_TITLE characters" }
    }
}

/** `material:setSubject` input; `null` or empty goes back to the subject the analysis found. */
@Serializable
data class MaterialSubjectInput(val workspaceId: Int, val id: Int, val subject: String?) {
    init {
        positive(workspaceId, "workspaceId")
        positive(id, "id")
        require(subject == null || subject.length <= MAX_SUBJECT_INPUT) {
            "subject is at most $MAX_SUBJECT_INPUT characters"
        }
    }
}

/** `material:delete` input. */
@Serializable
data class MaterialIdInput(val workspaceId: Int, val id: Int) {
    init {
        positive(workspaceId, "workspaceId")
        positive(id, "id")
    }
}

/** `material:setChunkLabel` input: the role, whether the chunk opens a unit, or both. */
@Serializable
data class ChunkLabelInput(
    val workspaceId: Int,
    val chunkId: Int,
    val role: ChunkRole? = null,
    val startsUnit: Boolean? = null,
) {
    init {
        positive(workspaceId, "workspaceId")
        positive(chunkId, "chunkId")
    }
}

/** A chunk of a material. */
@Serializable
data class ChunkInfo(
    val id: Int,
    val materialId: Int,
    val ordinal: Int,
    val page: Int?,
    val section: String?,
    val text: String,
    val role: ChunkRole?,
    val startsUnit: Boolean?,
    val unit: Int?,
)

/** `material:chunks` input; [role] is a role name or `none` (the chunks with no role). */
@Serializable
data class ChunksInput(
    val workspaceId: Int,
    val materialId: Int,
    val offset: Int? = null,
    val limit: Int? = null,
    val chunkId: Int? = null,
    val role: String? = null,
) {
    init {
        positive(workspaceId, "workspaceId")
        positive(materialId, "materialId")
        require(offset == null || offset >= 0) { "offset is not negative" }
        require(limit == null || limit in 1..MAX_CHUNK_PAGE) { "limit is 1 to $MAX_CHUNK_PAGE" }
        require(chunkId == null || chunkId >= 1) { "chunkId starts at 1" }
        require(role == null || role == "none" || ChunkRole.entries.any { it.wire == role }) { "unknown role" }
    }
}

/** A window of the chunks of a material, with where the neighbouring windows start. */
@Serializable
data class ChunkPage(
    val material: MaterialView,
    val chunks: List<ChunkInfo>,
    val total: Int,
    val offset: Int,
    val previousOffset: Int?,
    val nextOffset: Int?,
)

/** `material:search` input. */
@Serializable
data class SearchInput(
    val workspaceId: Int,
    val query: String,
    val limit: Int? = null,
    /** Search only in the materials that have all of these tags. */
    val tags: List<String> = emptyList(),
) {
    init {
        require(tags.size <= MAX_TAGS_PER_CALL) { "too many tags" }
        positive(workspaceId, "workspaceId")
        require(query.length <= MAX_QUERY) { "query is at most $MAX_QUERY characters" }
        require(limit == null || limit in 1..MAX_HITS) { "limit is 1 to $MAX_HITS" }
    }
}

@Serializable
data class SearchHit(
    val chunkId: Int,
    val materialId: Int,
    val materialTitle: String,
    val page: Int?,
    val section: String?,
    val text: String,
    val score: Double,
)

@Serializable
data class SearchOutput(val hits: List<SearchHit>)
