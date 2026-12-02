/*
 * Filename: generation/Plan.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.GenerationRequest
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.MaterialRow
import com.luk3rr.mind.core.store.WorkspaceStore

/** The batches of a request and what they were cut from. */
internal class Plan(
    val batches: List<List<SourceChunk>>,
    val planned: List<PlannedBatch>,
    /** Whether the batches are spread over the material; training takes the first ones, the most failed. */
    val spread: Boolean,
    val withAnalysis: Boolean,
    val onlyQuestions: Boolean,
) {
    val chunkCount get() = planned.sumOf { it.chunks.size }
}

internal fun perBatch(request: GenerationRequest) = if (request.cards()) CARDS_PER_BATCH else QUESTIONS_PER_BATCH

private fun notIndexed() = fail(
    ErrorCode.VALIDATION_ERROR,
    "O material ainda não foi indexado.",
    listOf(FieldError("materialId", "Aguarde a importação terminar.")),
)

private suspend fun topicChunks(store: WorkspaceStore, topicId: Int): Result<List<SourceChunk>> =
    when (val found = training(store, topicId)) {
        is Result.Fail -> found

        is Result.Ok -> if (found.data.chunks.isEmpty()) {
            fail(
                ErrorCode.VALIDATION_ERROR,
                "Não há trechos de origem para treinar este tópico.",
                listOf(FieldError("topicId", "Importe material que fale deste tópico.")),
            )
        } else {
            Result.Ok(found.data.chunks)
        }
    }

private suspend fun materialChunks(store: WorkspaceStore, request: GenerationRequest): Result<List<SourceChunk>> {
    val materialId = checkNotNull(request.materialId)
    val row = store.material(materialId)
    return when {
        row == null -> fail(ErrorCode.MATERIAL_NOT_FOUND, "Não existe material com id $materialId.")

        row.status != "indexed" -> notIndexed()

        else -> {
            val chunks = store.sourceChunks(materialId, request.pageFrom, request.pageTo).map(::SourceChunk)
            if (chunks.isEmpty()) {
                fail(
                    ErrorCode.VALIDATION_ERROR,
                    "Não há texto nesse recorte do material.",
                    listOf(FieldError("pageFrom", "Escolha outro intervalo de páginas.")),
                )
            } else {
                Result.Ok(chunks)
            }
        }
    }
}

private fun nothingToGenerate(request: GenerationRequest) = fail(
    ErrorCode.VALIDATION_ERROR,
    "Este material não tem conteúdo para gerar isso.",
    listOf(
        FieldError(
            "materialId",
            if (request.cards()) {
                "Não há conteúdo conceitual neste recorte (só questões ou páginas que não são conteúdo). " +
                    "Gere questões ou escolha outro intervalo."
            } else {
                "Não há conteúdo para questões neste recorte. Escolha outro intervalo de páginas."
            },
        ),
    ),
)

private fun planOf(request: GenerationRequest, chunks: List<SourceChunk>, material: MaterialRow?): Result<Plan> {
    val spread = request.topicId == null
    val analyzed = spread && material?.analyzedAt != null && chunks.any { it.row.role != null }
    val roles = chunks.map { it.row.role }.toSet()
    val onlyQuestions = analyzed && "concept" !in roles && "example" !in roles && "exam_question" in roles
    val batches = if (analyzed) unitBatches(chunks, request.kind) else makeBatches(chunks)
    if (analyzed && batches.isEmpty()) return nothingToGenerate(request)
    val planned = planFrom(batches, request.quantity, perBatch(request), spread)
    return Result.Ok(Plan(batches, planned, spread, analyzed, onlyQuestions))
}

/**
 * The batches of a request. A material whose chunks were analyzed is cut by unit, with only the roles that may be a
 * source for the kind of item; any other request is cut by size.
 */
internal suspend fun plan(store: WorkspaceStore, request: GenerationRequest): Result<Plan> {
    val topicId = request.topicId
    val chunks = if (topicId != null) topicChunks(store, topicId) else materialChunks(store, request)
    return when (chunks) {
        is Result.Fail -> chunks
        is Result.Ok -> planOf(request, chunks.data, request.materialId?.let { store.material(it) })
    }
}
