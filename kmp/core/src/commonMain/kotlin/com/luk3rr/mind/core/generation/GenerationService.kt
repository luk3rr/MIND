/*
 * Filename: generation/GenerationService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.authoring.normalizeForQuote
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.CancelOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.GenerationEstimate
import com.luk3rr.mind.core.contract.GenerationRequest
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.jobs.JobRunner
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.ModelBook
import com.luk3rr.mind.core.llm.ensureReady
import com.luk3rr.mind.core.review.parse
import com.luk3rr.mind.core.review.runViewOf
import com.luk3rr.mind.core.review.text
import com.luk3rr.mind.core.store.NewRun
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.text.collapseSpaces
import com.luk3rr.mind.core.text.trimJs
import com.luk3rr.mind.core.workspaces.TextNormalizer

private const val MAX_CARDS = 60
private const val MAX_QUESTIONS = 30
private const val MAX_INSTRUCTIONS = 500

/** How many approved items a run of variations starts from. */
private const val VARIATION_SEEDS = 15
private const val SEED_CHARS = 200

private fun invalidRequest(errors: List<FieldError>) =
    fail(ErrorCode.VALIDATION_ERROR, "Pedido de geração inválido.", errors)

internal fun GenerationRequest.cards() = kind == "card"

private fun subtypeErrors(request: GenerationRequest): List<FieldError> {
    val allowed = if (request.cards()) CARD_SUBTYPES else PROFILES.keys
    val top = if (request.cards()) MAX_CARDS else MAX_QUESTIONS
    val label = if (request.cards()) "Tipo de card" else "Perfil de questão"
    val name = if (request.cards()) "cards" else "questões"
    return listOfNotNull(
        FieldError("subtype", "$label desconhecido.").takeIf { request.subtype !in allowed },
        FieldError("quantity", "Peça de 1 a $top $name.").takeIf { request.quantity > top },
    )
}

private fun pageError(request: GenerationRequest): FieldError? {
    val from = request.pageFrom
    val to = request.pageTo
    return FieldError("pageTo", "A página final vem antes da inicial.").takeIf {
        from != null && to != null && to < from
    }
}

private fun validate(request: GenerationRequest): Result.Fail? {
    val source = FieldError("materialId", "Escolha um material ou um tópico para treinar.")
        .takeIf { request.materialId == null && request.topicId == null }
    val instructions = FieldError("instructions", "As instruções podem ter no máximo $MAX_INSTRUCTIONS caracteres.")
        .takeIf { trimJs(request.instructions.orEmpty()).length > MAX_INSTRUCTIONS }
    val errors = listOfNotNull(source) + subtypeErrors(request) + listOfNotNull(instructions, pageError(request))
    return if (errors.isEmpty()) null else invalidRequest(errors)
}

/**
 * What the prompts name as the subject: what the person said about the material, else what its analysis found, else its
 * title; none when training by topic, which mixes materials.
 */
internal suspend fun subjectOf(store: WorkspaceStore, request: GenerationRequest): String? {
    val row = request.materialId?.takeIf { request.topicId == null }?.let { store.material(it) } ?: return null
    return collapseSpaces(row.subjectUser.orEmpty()).ifEmpty { null }
        ?: collapseSpaces(row.subjectInferred.orEmpty()).ifEmpty { null }
        ?: row.title
}

/** The approved items of the material or topic that variations start from, newest first. */
internal suspend fun variationSeeds(store: WorkspaceStore, request: GenerationRequest): List<String> =
    store.approvedPayloads(request.kind, request.materialId, request.topicId, VARIATION_SEEDS)
        .map { collapseSpaces(parse(it).text(if (request.cards()) "front" else "statement")).take(SEED_CHARS) }
        .filter { it.isNotEmpty() }

/** Generates drafts: plans batches, calls the model in a background job and keeps the counts of the run. */
internal class GenerationService(
    private val stores: OpenWorkspaces,
    private val jobs: JobRunner,
    private val provider: LlmProvider,
    private val book: ModelBook,
    normalizer: TextNormalizer,
    private val nowMs: Clock,
) {
    private val runner = RunExecutor(
        stores,
        jobs,
        BatchGenerator(provider, normalizer, { normalizeForQuote(it, normalizer) }) { Iso.format(nowMs()) },
        normalizer,
    ) { Iso.format(nowMs()) }

    private suspend fun planned(request: GenerationRequest): Result<Plan> =
        validate(request) ?: stores.reading(request.workspaceId) { plan(it, request) }

    suspend fun estimate(request: GenerationRequest): Result<GenerationEstimate> {
        val plan = when (val found = planned(request)) {
            is Result.Fail -> return found
            is Result.Ok -> found.data
        }
        return Result.Ok(estimateOf(book, request, plan))
    }

    private suspend fun seedsProblem(request: GenerationRequest): Result.Fail? {
        if (request.variations != true) return null
        val seeds = stores.reading(request.workspaceId) { Result.Ok(variationSeeds(it, request)) }
        return when {
            seeds is Result.Fail -> seeds

            (seeds as Result.Ok).data.isEmpty() ->
                invalidRequest(listOf(FieldError("variations", "Ainda não há itens aprovados para fazer variações.")))

            else -> null
        }
    }

    private suspend fun refusal(request: GenerationRequest): Result.Fail? {
        val problem = planned(request) as? Result.Fail ?: seedsProblem(request)
        return problem ?: try {
            book.ensureReady(provider)
            null
        } catch (refused: LlmException) {
            fail(refused.code, refused.message.orEmpty())
        }
    }

    /** Checks the request, creates the run and queues its job. */
    suspend fun start(request: GenerationRequest): Result<RunView> {
        refusal(request)?.let { return it }
        val model = book.generationModel()
        val judgeModel = book.judgeModel()
        var ids = 0 to 0
        val created = stores.writing(request.workspaceId) { store ->
            ids = create(store, request, model)
            get(store, ids.first)
        }
        if (created is Result.Ok) {
            val (runId, jobId) = ids
            val job = RunJob(request, runId, jobId, model, judgeModel)
            jobs.launch(request.workspaceId, jobId) { runner.run(job) }
        }
        return created
    }

    private suspend fun create(
        store: WritableWorkspaceStore,
        request: GenerationRequest,
        model: String,
    ): Pair<Int, Int> {
        val now = Iso.format(nowMs())
        val run = NewRun(
            kind = request.kind,
            subtype = request.subtype,
            materialId = request.materialId.takeIf { request.topicId == null },
            pageFrom = request.pageFrom,
            pageTo = request.pageTo,
            topicId = request.topicId,
            model = model,
            requested = request.quantity,
            createdAt = now,
        )
        return store.write {
            val runId = insertRun(run)
            val jobId = insertJob("generate_${request.kind}s", now)
            setRunJob(runId, jobId)
            runId to jobId
        }
    }

    suspend fun get(store: WorkspaceStore, runId: Int): Result<RunView> =
        store.run(runId)?.let { Result.Ok(runViewOf(it)) }
            ?: fail(ErrorCode.RUN_NOT_FOUND, "Não existe geração com id $runId.")

    suspend fun cancel(store: WorkspaceStore, workspaceId: Int, runId: Int): Result<CancelOutput> =
        when (val found = get(store, runId)) {
            is Result.Fail -> found
            is Result.Ok -> Result.Ok(CancelOutput(found.data.jobId?.let { jobs.cancel(workspaceId, it) } == true))
        }
}
