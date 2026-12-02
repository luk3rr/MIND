/*
 * Filename: jobs/JobRunner.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.jobs

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.WorkspaceWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** A failure of a job, with the code and the message its row keeps. */
class JobFailure(val code: ErrorCode, message: String, cause: Throwable? = null) : Exception(message, cause)

/** Thrown by the work of a job that stops because the person cancelled it. */
class JobCancelled : Exception("Job cancelled")

/** The job rows of one workspace and the work behind them. */
internal class JobRunner(private val stores: OpenWorkspaces, private val nowMs: Clock) {
    // One thread at a time: the jobs of this process take turns, so what a job shares with its parts needs no locks.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

    // Also read and written by whoever starts a job or opens a workspace, so it is guarded.
    private val active = mutableSetOf<Pair<Int, Int>>()
    private val recovered = mutableSetOf<Int>()
    private val cancelled = mutableSetOf<Pair<Int, Int>>()

    /** Asks an active job to stop; `false` when this process is not running it. The work decides when to stop. */
    fun cancel(workspaceId: Int, jobId: Int): Boolean = synchronized(active) {
        val key = workspaceId to jobId
        (key in active).also { running -> if (running) cancelled += key }
    }

    fun isCancelled(workspaceId: Int, jobId: Int): Boolean = synchronized(active) { workspaceId to jobId in cancelled }

    /** Waits until every job that was started, and every job those started, has ended. */
    suspend fun awaitIdle() {
        while (true) {
            val pending = scopeJobs().filter { it.isActive }
            if (pending.isEmpty()) return
            pending.forEach { it.join() }
        }
    }

    private fun scopeJobs(): List<Job> = checkNotNull(scope.coroutineContext[Job]).children.toList()

    fun close() = scope.cancel()

    /** Writes in the workspace; a workspace that was closed meanwhile is left alone. */
    suspend fun write(workspaceId: Int, block: WorkspaceWriter.() -> Unit) {
        stores.writing(workspaceId) { store ->
            store.write(block)
            Result.Ok(Unit)
        }
    }

    /** Runs [work] as the job [jobId]: running, then done, or failed with the reason it threw. */
    fun launch(workspaceId: Int, jobId: Int, work: suspend () -> Unit) {
        val key = workspaceId to jobId
        val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                write(workspaceId) { setJobState(jobId, "running", Iso.format(nowMs())) }
                work()
                end(workspaceId, jobId, if (isCancelled(workspaceId, jobId)) "cancelled" else "done")
            } catch (_: JobCancelled) {
                end(workspaceId, jobId, "cancelled")
            } catch (stopped: CancellationException) {
                throw stopped
            } catch (failure: JobFailure) {
                failed(workspaceId, jobId, failure.code, failure.message.orEmpty())
            } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
                failed(workspaceId, jobId, ErrorCode.INTERNAL_ERROR, failure.message.orEmpty())
            }
        }
        synchronized(active) { active += key }
        job.invokeOnCompletion {
            synchronized(active) {
                active -= key
                cancelled -= key
            }
        }
        job.start()
    }

    private suspend fun end(workspaceId: Int, jobId: Int, state: String) {
        write(workspaceId) { setJobState(jobId, state, Iso.format(nowMs())) }
    }

    private suspend fun failed(workspaceId: Int, jobId: Int, code: ErrorCode, detail: String) {
        write(workspaceId) { setJobState(jobId, "failed", Iso.format(nowMs()), code.name, detail) }
    }

    /**
     * The first time the workspace is opened for writing, marks the jobs it still has as active, and that this
     * process is not running, as failed with `INTERRUPTED`: the app that ran them was closed.
     */
    suspend fun recover(workspaceId: Int) {
        if (synchronized(active) { !recovered.add(workspaceId) }) return
        stores.writing(workspaceId) { store ->
            val queued = store.activeJobs()
            val lost = synchronized(active) { queued.filter { workspaceId to it !in active } }
            if (lost.isNotEmpty()) {
                val at = Iso.format(nowMs())
                store.write {
                    lost.forEach {
                        setJobState(
                            it,
                            "failed",
                            at,
                            ErrorCode.INTERRUPTED.name,
                            "O aplicativo foi reiniciado durante a execução.",
                        )
                    }
                }
            }
            Result.Ok(Unit)
        }
    }
}
