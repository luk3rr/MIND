/*
 * Filename: library/LibraryService.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.contract.ChunkInfo
import com.luk3rr.mind.core.contract.ChunkLabelInput
import com.luk3rr.mind.core.contract.ChunkPage
import com.luk3rr.mind.core.contract.ChunkRole
import com.luk3rr.mind.core.contract.ChunksInput
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SearchHit
import com.luk3rr.mind.core.contract.SearchInput
import com.luk3rr.mind.core.contract.SearchOutput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.ChunkRow
import com.luk3rr.mind.core.store.MaterialRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.text.collapseSpaces

internal const val MAX_TITLE_LENGTH = 200
private const val MAX_SUBJECT = 200
private const val PAGE_SIZE = 20
private const val DEFAULT_HITS = 20
private const val MAX_TERMS = 32
private val TERM = Regex("[\\p{L}\\p{N}_]+")

internal fun notFound(id: Int) = fail(ErrorCode.MATERIAL_NOT_FOUND, "Não existe material com id $id.")

internal fun invalid(field: String, message: String, detail: String = message) =
    fail(ErrorCode.VALIDATION_ERROR, message, listOf(FieldError(field, detail)))

private fun ChunkRow.info() = ChunkInfo(
    id = id,
    materialId = materialId,
    ordinal = ordinal,
    page = page,
    section = section,
    text = text,
    role = role?.let { name -> ChunkRole.entries.first { it.wire == name } },
    startsUnit = startsUnit?.let { it == 1 },
    unit = unit,
)

/** An FTS5 query from free text: each word quoted and joined by OR; `null` when there is no word. */
internal fun matchQuery(query: String): String? {
    val terms = TERM.findAll(query).map { it.value }.take(MAX_TERMS).toList()
    return terms.takeIf { it.isNotEmpty() }?.joinToString(" OR ") { "\"$it\"" }
}

/** Materials, their chunks and the search (BM25). */
internal class LibraryService {
    suspend fun list(store: WorkspaceStore): MaterialList {
        val rows = store.materials()
        return MaterialList(
            rows.map { viewOf(it, store.eligibleQuestions(it.id).size) },
            tagsInUse(rows),
        )
    }

    internal suspend fun get(store: WorkspaceStore, id: Int): MaterialRow? = store.material(id)

    private suspend fun view(store: WorkspaceStore, id: Int): Result<MaterialView> =
        get(store, id)?.let { Result.Ok(viewOf(it)) } ?: notFound(id)

    /** Marks a PDF as read, or as not read; where the person is in it stays. */
    suspend fun setRead(store: WritableWorkspaceStore, id: Int, read: Boolean): Result<MaterialView> {
        val material = get(store, id)
        val uid = store.materialUid(id)
        return when {
            material == null || uid == null -> notFound(id)

            material.kind != "pdf" -> invalid("id", "Só um PDF pode ser marcado como lido.", "Escolha um PDF.")

            else -> {
                store.write { saveMeta(readKey(uid), readValue(read)) }
                view(store, id)
            }
        }
    }

    suspend fun rename(store: WritableWorkspaceStore, id: Int, raw: String): Result<MaterialView> {
        val title = collapseSpaces(raw)
        return when {
            get(store, id) == null -> notFound(id)

            title.isEmpty() -> invalid("title", "O nome do material não pode ser vazio.", "Informe um nome.")

            title.length > MAX_TITLE_LENGTH ->
                invalid(
                    "title",
                    "O nome pode ter no máximo $MAX_TITLE_LENGTH caracteres.",
                    "No máximo $MAX_TITLE_LENGTH caracteres.",
                )

            else -> {
                store.write { renameMaterial(id, title) }
                view(store, id)
            }
        }
    }

    suspend fun setSubject(store: WritableWorkspaceStore, id: Int, raw: String?): Result<MaterialView> {
        val subject = collapseSpaces(raw.orEmpty())
        return when {
            get(store, id) == null -> notFound(id)

            subject.length > MAX_SUBJECT ->
                invalid(
                    "subject",
                    "A disciplina pode ter no máximo $MAX_SUBJECT caracteres.",
                    "No máximo $MAX_SUBJECT caracteres.",
                )

            else -> {
                store.write { setSubject(id, subject.ifEmpty { null }) }
                view(store, id)
            }
        }
    }

    suspend fun setChunkLabel(store: WritableWorkspaceStore, input: ChunkLabelInput): Result<ChunkInfo> {
        val target = store.chunk(input.chunkId)
        val owner = target?.let { get(store, it.materialId) }
        return when {
            target == null -> invalid("chunkId", "Trecho não encontrado.")

            input.role == null && input.startsUnit == null ->
                invalid("chunkId", "Informe o papel ou o início de unidade.")

            owner == null -> notFound(target.materialId)

            analysisOf(owner).state != com.luk3rr.mind.core.contract.AnalysisState.DONE ->
                invalid("chunkId", "Analise o material antes de corrigir os papéis.")

            else -> {
                store.write {
                    updateChunk(input.chunkId, input.role?.wire, input.startsUnit?.let { if (it) 1 else 0 })
                    renumberUnits(target.materialId)
                }
                Result.Ok(checkNotNull(store.chunk(input.chunkId)).info())
            }
        }
    }

    /** Removes the material and its chunks; the caller removes the folder of its file. */
    suspend fun delete(store: WritableWorkspaceStore, id: Int): Result<EmptyOutput> {
        if (get(store, id) == null) return notFound(id)
        store.write { deleteMaterial(id) }
        return Result.Ok(EmptyOutput())
    }

    suspend fun chunks(store: WorkspaceStore, input: ChunksInput): Result<ChunkPage> {
        val material = get(store, input.materialId) ?: return notFound(input.materialId)
        val size = input.limit ?: PAGE_SIZE
        var start = maxOf(input.offset ?: 0, 0)
        input.chunkId?.let { id ->
            store.chunkOffset(input.materialId, id)?.let { before -> start = before - before % size }
        }
        val total = store.chunkCount(input.materialId, input.role)
        return Result.Ok(
            ChunkPage(
                material = viewOf(material),
                chunks = store.chunks(input.materialId, start, size, input.role).map { it.info() },
                total = total,
                offset = start,
                previousOffset = if (start > 0) maxOf(start - size, 0) else null,
                nextOffset = if (start + size < total) start + size else null,
            ),
        )
    }

    suspend fun search(store: WorkspaceStore, input: SearchInput): Result<SearchOutput> {
        val limit = input.limit ?: DEFAULT_HITS
        val match = matchQuery(input.query)
        val filter = MaterialFilter(input.tags.toSet())
        val rows = when {
            match == null -> emptyList()

            !filter.active -> store.search(match, limit)

            else -> {
                val allowed = list(store).materials.filteredBy(filter).map { it.id }.toSet()
                store.searchIn(match, limit, allowed)
            }
        }
        return Result.Ok(
            SearchOutput(
                rows.map {
                    SearchHit(it.chunkId, it.materialId, it.materialTitle, it.page, it.section, it.text, -it.rank)
                },
            ),
        )
    }
}
