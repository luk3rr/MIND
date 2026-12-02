/*
 * Filename: generation/RunExecutor.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.contract.DiscardNote
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.GenerationRequest
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.jobs.JobCancelled
import com.luk3rr.mind.core.jobs.JobFailure
import com.luk3rr.mind.core.jobs.JobRunner
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.store.RunCounts
import com.luk3rr.mind.core.store.RunRow
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.text.trimJs
import com.luk3rr.mind.core.topics.cleanTopic
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private const val CONCURRENT_BATCHES = 2
private const val LOG_LIMIT = 20
private val NOTES = ListSerializer(DiscardNote.serializer())

/** What the job of a run was started with. */
internal class RunJob(
    val request: GenerationRequest,
    val runId: Int,
    val jobId: Int,
    val model: String,
    val judgeModel: String,
)

/** What every batch of a run shares, and how far the run is. */
private class Progress(
    val job: RunJob,
    val subject: String?,
    val extra: PromptExtra,
    val avoid: List<String>,
    val topicId: Int?,
    var total: Int,
) {
    var accepted = 0
    var finished = 0
    val permits = Semaphore(CONCURRENT_BATCHES)

    /** Held while a batch is stored and counted, so two batches never both take the last places. */
    val storing = Mutex()
}

private fun <T> Result<T>.orFail(): T = when (this) {
    is Result.Ok -> data
    is Result.Fail -> throw JobFailure(error.code, error.message)
}

private fun countsAfter(row: RunRow, outcome: BatchOutcome): RunCounts {
    val log = Json.decodeFromString(NOTES, row.discardLog)
    val room = maxOf(LOG_LIMIT - log.size, 0)
    return RunCounts(
        generated = row.generated + outcome.accepted,
        discardedNoSource = row.discardedNoSource + outcome.noSource,
        discardedInvalid = row.discardedInvalid + outcome.invalid,
        discardedDuplicate = row.discardedDuplicate + outcome.duplicate,
        discardedUnsupported = row.discardedUnsupported + outcome.unsupported,
        discardedOutOfScope = row.discardedOutOfScope + outcome.outOfScope,
        costUsd = row.costUsd + outcome.costUsd,
        discardLog = if (room > 0) Json.encodeToString(NOTES, log + outcome.log.take(room)) else row.discardLog,
    )
}

/** Runs the batches of a generation: two at a time, then one more round when items are still missing. */
internal class RunExecutor(
    private val stores: OpenWorkspaces,
    private val jobs: JobRunner,
    private val generator: BatchGenerator,
    private val normalizer: TextNormalizer,
    private val now: () -> String,
) {
    /** The store of the run. What is asked of the model runs outside `writing`, which would hide why it failed. */
    private suspend fun store(job: RunJob): WritableWorkspaceStore =
        stores.writing(job.request.workspaceId) { Result.Ok(it) }.orFail()

    /** The topic called [name] (any case), created when it does not exist; `null` when there is no name. */
    private suspend fun namedTopic(job: RunJob): Int? {
        val name = job.request.topicName?.let(::cleanTopic) ?: return null
        val store = store(job)
        return store.topicIdByLowerName(name.lowercase()) ?: store.write { insertTopic(name) }
    }

    private suspend fun prepare(job: RunJob, plan: Plan): Progress {
        val request = job.request
        // Variations start from the approved items, so the "do not repeat" list would contradict them.
        val store = store(job)
        val seeds = if (request.variations == true) variationSeeds(store, request) else emptyList()
        val trained = request.topicId?.takeIf { seeds.isEmpty() }
        val avoid = trained?.let { training(store, it).orFail().avoid }.orEmpty()
        val subject = subjectOf(store, request)
        val instructions = request.instructions?.let(::trimJs)?.ifEmpty { null }
        // Training puts the items in the trained topic; otherwise the person may name one for the run.
        val topicId = request.topicId ?: namedTopic(job)
        return Progress(job, subject, PromptExtra(instructions, seeds), avoid, topicId, plan.planned.size)
    }

    suspend fun run(job: RunJob) {
        val store = store(job)
        store.write { setRunStatus(job.runId, "running") }
        val plan = plan(store, job.request).orFail()
        if (plan.withAnalysis) store.write { setRunAnalyzed(job.runId) }
        val progress = prepare(job, plan)
        val failure = round(progress, plan.planned) ?: secondRound(progress, plan)
        finish(job, failure)
    }

    /** The model may return fewer items than asked and the judge may drop some: one more round over unused content. */
    private suspend fun secondRound(progress: Progress, plan: Plan): Exception? {
        val request = progress.job.request
        val missing = request.quantity - progress.accepted
        val more = if (missing >
            0
        ) {
            planMore(plan.batches, plan.planned, missing, perBatch(request), plan.spread)
        } else {
            emptyList()
        }
        if (more.isEmpty()) return null
        progress.total += more.size
        store(progress.job).write { setRunRounds(progress.job.runId, 2) }
        return round(progress, more)
    }

    /** Every batch is tried even when another one fails; the failure of the first one in order is returned. */
    private suspend fun round(progress: Progress, batches: List<PlannedBatch>): Exception? = coroutineScope {
        batches.map { batch ->
            async {
                progress.permits.withPermit { attempt(progress, batch) }
            }
        }.awaitAll().firstNotNullOfOrNull { it }
    }

    private suspend fun attempt(progress: Progress, batch: PlannedBatch): Exception? = try {
        if (jobs.isCancelled(progress.job.request.workspaceId, progress.job.jobId)) throw JobCancelled()
        one(progress, batch)
        null
    } catch (stopped: CancellationException) {
        throw stopped
    } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
        failure
    }

    private suspend fun one(progress: Progress, batch: PlannedBatch) {
        val job = progress.job
        val prompt = ItemPrompt(
            job.request.subtype,
            batch.count,
            batch.chunks,
            progress.subject,
            progress.avoid,
            progress.extra,
        )
        val request = BatchRequest(job.runId, job.request.kind, prompt, job.model, job.judgeModel, progress.topicId)
        val store = store(job)
        val (candidates, outcome) = generator.propose(store, request)
        progress.storing.withLock {
            generator.store(store, request, candidates, outcome, job.request.quantity - progress.accepted)
            progress.accepted += outcome.accepted
            progress.finished += 1
            val row = checkNotNull(store.run(job.runId))
            val done = minOf(progress.finished.toDouble() / progress.total, 1.0)
            store.write {
                saveRunCounts(job.runId, countsAfter(row, outcome))
                setJobProgress(job.jobId, done, "lote ${progress.finished} de ${progress.total}")
            }
        }
    }

    /** Records how the run ended; a failure goes on to the job. */
    private suspend fun finish(job: RunJob, failure: Exception?) {
        val (status, code) = when (failure) {
            null -> "done" to null
            is JobCancelled -> "cancelled" to null
            is LlmException -> "partial" to failure.code
            is JobFailure -> "partial" to failure.code
            else -> "partial" to ErrorCode.INTERNAL_ERROR
        }
        val detail = code?.let { failure?.message.orEmpty() }
        store(job).write { finishRun(job.runId, status, code?.name, detail, now()) }
        when (failure) {
            null -> Unit
            is LlmException -> throw JobFailure(failure.code, failure.message.orEmpty(), failure)
            else -> throw failure
        }
    }
}
