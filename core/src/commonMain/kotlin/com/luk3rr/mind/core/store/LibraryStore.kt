/*
 * Filename: store/LibraryStore.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** A job of the queue, as far as a material shows it. */
data class JobRow(val state: String, val progress: Double, val errorCode: String?, val errorDetail: String?)

/** A row of `material` with the jobs it points to and how many chunks it has. */
data class MaterialRow(
    val id: Int,
    val title: String,
    val kind: String,
    val filename: String,
    val storedPath: String,
    val status: String,
    val pageCount: Int?,
    val charCount: Int?,
    val ocrConfidence: Double?,
    val jobId: Int?,
    val errorCode: String?,
    val errorDetail: String?,
    val sourceUrl: String?,
    val subjectUser: String?,
    val subjectInferred: String?,
    val analyzedAt: String?,
    val createdAt: String,
    val importJob: JobRow?,
    val analysisJob: JobRow?,
    val chunkCount: Int,
    /** The folder it is in; `null` when it is in none or the folder was deleted. */
    val folderId: Int? = null,
    /** Its tags, by name without regard to case, in alphabetical order. */
    val tags: List<String> = emptyList(),
)

/** A live folder with how many live materials it holds. */
data class FolderRow(val id: Int, val name: String, val materialCount: Int)

/** A row of `chunk`; [startsUnit] is 1, 0 or `null` as the table has it. */
data class ChunkRow(
    val id: Int,
    val materialId: Int,
    val ordinal: Int,
    val page: Int?,
    val section: String?,
    val text: String,
    val role: String?,
    val startsUnit: Int?,
    val unit: Int?,
)

/** A chunk found by the search, with the BM25 rank (lower is better). */
data class SearchRow(
    val chunkId: Int,
    val materialId: Int,
    val materialTitle: String,
    val page: Int?,
    val section: String?,
    val text: String,
    val rank: Double,
)

/** The reads of the library: materials, their chunks and the search. */
interface LibraryReads {
    /** The drawings on a material, erased ones included, the oldest first. */
    suspend fun inkOf(materialId: Int): List<InkRow> = emptyList()

    /** Every material, newest first. */
    suspend fun materials(): List<MaterialRow>

    suspend fun material(id: Int): MaterialRow?

    /** The chunks of a material in order; [role] is a role name, `none` for the ones with no role, or `null`. */
    suspend fun chunks(materialId: Int, offset: Int, limit: Int, role: String?): List<ChunkRow>

    suspend fun chunkCount(materialId: Int, role: String?): Int

    /** How many chunks come before [chunkId] in its material; `null` when the chunk is not in that material. */
    suspend fun chunkOffset(materialId: Int, chunkId: Int): Int?

    suspend fun chunk(id: Int): ChunkRow?

    /** BM25 over the chunks for an FTS5 [match] expression. */
    suspend fun search(match: String, limit: Int): List<SearchRow>

    /** The ids of the jobs the workspace still has as queued or running. */
    suspend fun activeJobs(): List<Int> = emptyList()

    /** The folders, alphabetical without regard to case. */
    suspend fun folders(): List<FolderRow> = emptyList()

    /** [search] over the chunks of the materials [materialIds] only. */
    suspend fun searchIn(match: String, limit: Int, materialIds: Set<Int>): List<SearchRow> =
        search(match, Int.MAX_VALUE).filter { it.materialId in materialIds }.take(limit)
}

/** The writes of the library. */
interface LibraryWriter {
    /** Writes drawings on a material as they are now; the creation of one that exists stays. */
    fun saveInk(materialId: Int, rows: List<InkRow>): Unit = error("not available here")

    /** Sets the title and, with it, the title copied into the items that came from the material. */
    fun renameMaterial(id: Int, title: String)

    fun setSubject(id: Int, subject: String?)

    /** Changes the role and/or whether the chunk opens a unit; a `null` leaves that column as it is. */
    fun updateChunk(id: Int, role: String?, startsUnit: Int?)

    /** Numbers the units of a material again from the chunks that open one (the first always does). */
    fun renumberUnits(materialId: Int)

    /** Deletes the material and, with it, its chunks. */
    fun deleteMaterial(id: Int)

    /** Adds a folder and returns its id. */
    fun insertFolder(name: String): Int = error("not supported here")

    fun renameFolder(id: Int, name: String): Unit = error("not supported here")

    /** Puts the materials of the folder in no folder and deletes the folder. */
    fun deleteFolder(id: Int): Unit = error("not supported here")

    /** Puts the materials in the folder, or in none when [folderId] is `null`; the ones already there are left. */
    fun moveMaterials(ids: List<Int>, folderId: Int?): Unit = error("not supported here")

    /** Adds the tags to the material (one already there keeps its spelling) and takes the others away. */
    fun changeTags(materialId: Int, add: List<String>, remove: List<String>): Unit = error("not supported here")
}

/** The library of a workspace that has nothing in it, for fakes. */
object EmptyLibraryReads : LibraryReads {
    override suspend fun materials() = emptyList<MaterialRow>()

    override suspend fun material(id: Int): MaterialRow? = null

    override suspend fun chunks(materialId: Int, offset: Int, limit: Int, role: String?) = emptyList<ChunkRow>()

    override suspend fun chunkCount(materialId: Int, role: String?) = 0

    override suspend fun chunkOffset(materialId: Int, chunkId: Int): Int? = null

    override suspend fun chunk(id: Int): ChunkRow? = null

    override suspend fun search(match: String, limit: Int) = emptyList<SearchRow>()
}
