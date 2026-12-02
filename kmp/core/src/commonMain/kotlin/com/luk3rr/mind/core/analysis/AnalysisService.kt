/*
 * Filename: analysis/AnalysisService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.analysis

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.AnalysisInfo
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.AnalyzeOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.jobs.JobFailure
import com.luk3rr.mind.core.jobs.JobRunner
import com.luk3rr.mind.core.library.analysisOf
import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.Message
import com.luk3rr.mind.core.llm.ModelBook
import com.luk3rr.mind.core.llm.ensureReady
import com.luk3rr.mind.core.store.ChunkRow
import com.luk3rr.mind.core.store.MaterialRow
import com.luk3rr.mind.core.store.WorkspaceStore
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** How many windows are asked at the same time. */
private const val CONCURRENCY = 3

/** How many times a window is asked when the provider fails. */
private const val WINDOW_ATTEMPTS = 3

/** What one run of an analysis works on and has found so far. */
private class Run(
    val workspaceId: Int,
    val materialId: Int,
    val jobId: Int,
    val model: String,
    val chunks: List<ChunkRow>,
    val windows: List<IntRange>,
) {
    val results = arrayOfNulls<WindowResult>(windows.size)
    var subject: String? = null
    var finished = 0
}

/**
 * The windows still to ask. One whose chunks were all classified by an earlier try is not asked again, except the
 * first one, which is where the subject comes from.
 */
private fun pendingWindows(run: Run): List<Int> = run.windows.indices.filter { index ->
    val rows = run.chunks.slice(run.windows[index])
    val known = index > 0 && rows.all { it.role != null }
    if (known) {
        run.results[index] = WindowResult(
            run.windows[index].first,
            rows.size,
            rows.mapIndexed { position, row -> Verdict(position, checkNotNull(row.role), row.startsUnit == 1) },
        )
    }
    !known
}

/**
 * Reads the chunks of a material in windows and says what each one is, which chunks belong together and what the
 * material is about. It runs as a background job with the analysis model.
 */
internal class AnalysisService(
    private val stores: OpenWorkspaces,
    private val jobs: JobRunner,
    private val provider: LlmProvider,
    private val book: ModelBook,
    private val nowMs: Clock,
) {
    private fun notFound(id: Int) = fail(ErrorCode.MATERIAL_NOT_FOUND, "Não existe material com id $id.")

    private suspend fun material(workspaceId: Int, id: Int): Result<MaterialRow> =
        stores.reading(workspaceId) { store -> store.material(id)?.let { Result.Ok(it) } ?: notFound(id) }

    /**
     * Queues the analysis of an indexed material; does nothing when one is already running. With [automatic] a
     * missing key, consent or room under the limit only means no analysis (the person did not ask for it).
     */
    suspend fun start(workspaceId: Int, materialId: Int, automatic: Boolean = false): Result<AnalyzeOutput> {
        val row = when (val found = material(workspaceId, materialId)) {
            is Result.Fail -> return found
            is Result.Ok -> found.data
        }
        val current = analysisOf(row)
        return when {
            row.status != "indexed" -> fail(
                ErrorCode.VALIDATION_ERROR,
                "O material ainda não foi indexado.",
                listOf(FieldError("id", "Aguarde a importação terminar.")),
            )

            current.state == AnalysisState.ANALYZING -> Result.Ok(AnalyzeOutput(false, current))

            row.chunkCount == 0 -> {
                jobs.write(workspaceId) { finishAnalysis(materialId, null, Iso.format(nowMs())) }
                status(workspaceId, materialId, started = false)
            }

            else -> queue(workspaceId, materialId, current, automatic)
        }
    }

    private suspend fun queue(
        workspaceId: Int,
        materialId: Int,
        current: AnalysisInfo,
        automatic: Boolean,
    ): Result<AnalyzeOutput> {
        try {
            book.ensureReady(provider)
        } catch (refusal: LlmException) {
            return if (automatic) {
                Result.Ok(AnalyzeOutput(false, current))
            } else {
                fail(refusal.code, refusal.message.orEmpty())
            }
        }
        val created = stores.writing(workspaceId) { store ->
            var jobId = 0
            store.write {
                jobId = insertJob("analysis", Iso.format(nowMs()))
                setAnalysisJob(materialId, jobId)
            }
            Result.Ok(jobId)
        }
        return when (created) {
            is Result.Fail -> created

            is Result.Ok -> {
                val view = status(workspaceId, materialId, started = true)
                jobs.launch(workspaceId, created.data) { analyze(workspaceId, materialId, created.data) }
                view
            }
        }
    }

    private suspend fun status(workspaceId: Int, materialId: Int, started: Boolean): Result<AnalyzeOutput> =
        when (val found = material(workspaceId, materialId)) {
            is Result.Fail -> found
            is Result.Ok -> Result.Ok(AnalyzeOutput(started, analysisOf(found.data)))
        }

    private suspend fun chunksOf(workspaceId: Int, materialId: Int): List<ChunkRow> {
        val read = stores.reading(workspaceId) { store: WorkspaceStore ->
            Result.Ok(store.chunks(materialId, 0, Int.MAX_VALUE, null))
        }
        return (read as? Result.Ok)?.data.orEmpty()
    }

    private suspend fun analyze(workspaceId: Int, materialId: Int, jobId: Int) {
        val chunks = chunksOf(workspaceId, materialId)
        val run = Run(workspaceId, materialId, jobId, book.analysisModel(), chunks, windowsOf(chunks.size))
        val pending = ArrayDeque(pendingWindows(run))
        run.finished = run.windows.size - pending.size
        askAll(run, pending)
        finish(run)
    }

    /** A few windows at a time; the first failure stops the ones not yet started. */
    private suspend fun askAll(run: Run, pending: ArrayDeque<Int>) {
        var failure: Exception? = null
        coroutineScope {
            repeat(minOf(CONCURRENCY, pending.size)) {
                launch {
                    while (failure == null) {
                        val index = pending.removeFirstOrNull() ?: break
                        try {
                            window(run, index)
                        } catch (error: LlmException) {
                            if (failure == null) failure = JobFailure(error.code, error.message.orEmpty())
                        }
                    }
                }
            }
        }
        failure?.let { throw it }
    }

    /** One call of the model for one window; a failure of the provider is tried again, a limit or a key never is. */
    private suspend fun ask(messages: List<Message>, model: String): ClassifyBatch {
        var attempt = 1
        while (true) {
            try {
                val options = CompleteOptions(model, purpose = "analysis", schemaName = "ClassifyBatch")
                return provider.complete(messages, CLASSIFY_SCHEMA, options, ::parseClassifyBatch).value
            } catch (error: LlmException) {
                if (error.code != ErrorCode.PROVIDER_ERROR || attempt >= WINDOW_ATTEMPTS) throw error
                attempt += 1
            }
        }
    }

    private suspend fun window(run: Run, index: Int) {
        val range = run.windows[index]
        val part = run.chunks.slice(range)
        val value = ask(buildClassifyMessages(part.map { it.text }, index + 1, run.windows.size), run.model)
        run.results[index] = WindowResult(range.first, part.size, value.chunks)
        if (index == 0) run.subject = cleanSubject(value.subject)
        run.finished += 1
        val done = run.finished
        // What each window found is kept as soon as it is known, so a failure later on does not lose it.
        jobs.write(run.workspaceId) {
            for (verdict in value.chunks) {
                val target = part.getOrNull(verdict.index) ?: continue
                updateChunk(target.id, verdict.role, if (verdict.startsUnit) 1 else 0)
            }
            setJobProgress(run.jobId, done.toDouble() / run.windows.size, "parte $done de ${run.windows.size}")
        }
    }

    private suspend fun finish(run: Run) {
        val merged = mergeWindows(run.results.filterNotNull(), run.chunks.size)
        jobs.write(run.workspaceId) {
            merged.forEachIndexed { position, entry ->
                setChunkClass(run.chunks[position].id, entry.role, entry.startsUnit, entry.unit)
            }
            finishAnalysis(run.materialId, run.subject, Iso.format(nowMs()))
            setJobProgress(run.jobId, 1.0, "análise concluída")
        }
    }
}
