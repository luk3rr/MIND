/*
 * Filename: TimeApiImpl.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeLeaveInput
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeStartInput
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.time.TimeEngine
import com.luk3rr.mind.core.time.TimeEngines
import com.luk3rr.mind.core.time.TimeLimits
import com.luk3rr.mind.core.time.TimeTarget
import com.luk3rr.mind.core.time.limits
import kotlinx.coroutines.flow.Flow

/** The study timer over the open workspaces. Every call on one needs a workspace the app may write. */
@Suppress("TooManyFunctions") // one function per operation of the timer
internal class TimeApiImpl(private val engines: TimeEngines) : TimeApi {
    override val changes: Flow<TimeState> = engines.changes

    /** Runs one change of the timer in a transaction and answers the state that results. */
    private suspend fun change(workspaceId: Int, step: (WorkspaceWriter, TimeEngine, TimeLimits) -> Unit) =
        engines.run(workspaceId) { store, engine, settings ->
            store.write { step(this, engine, settings.limits) }
            Result.Ok(engines.stateOf(store, engine, settings))
        }

    /** Runs one step on every timer there is, each in its own workspace. */
    private suspend fun everywhere(step: (WorkspaceWriter, TimeEngine, TimeLimits) -> Unit): Result<EmptyOutput> {
        var failed: Result.Fail? = null
        engines.ids.forEach { id ->
            val result = change(id, step)
            if (result is Result.Fail) failed = result
        }
        return failed ?: Result.Ok(EmptyOutput())
    }

    override suspend fun state(input: WorkspaceOnlyInput): Result<TimeState> =
        change(input.workspaceId) { writer, engine, limits -> engine.expire(writer, limits) }

    override suspend fun start(input: TimeStartInput): Result<TimeState> {
        engines.yieldAllBut(input.workspaceId)
        return engines.run(input.workspaceId) { store, engine, settings ->
            if (input.topicId != null && engine.status == TimeStatus.IDLE &&
                !store.topicExists(input.topicId)
            ) {
                return@run fail(ErrorCode.TOPIC_NOT_FOUND, "Tópico não encontrado.")
            }
            store.write { engine.start(this, input.topicId, settings.limits) }
            Result.Ok(engines.stateOf(store, engine, settings))
        }
    }

    override suspend fun pause(input: WorkspaceOnlyInput): Result<TimeState> =
        change(input.workspaceId) { writer, engine, limits -> engine.pause(writer, limits) }

    override suspend fun resume(input: WorkspaceOnlyInput): Result<TimeState> {
        engines.yieldAllBut(input.workspaceId)
        return change(input.workspaceId) { writer, engine, limits -> engine.resume(writer, limits) }
    }

    override suspend fun stop(input: WorkspaceOnlyInput): Result<TimeState> =
        change(input.workspaceId) { writer, engine, limits -> engine.stop(writer, limits) }

    override suspend fun activity(input: TimeActivityInput): Result<EmptyOutput> {
        engines.yieldAllBut(input.workspaceId)
        return engines.run(input.workspaceId) { store, engine, settings ->
            if (settings.autoEnabled) {
                val reading = input.source == ActivitySource.READING
                val topic = if (reading) null else input.itemId?.let { store.topicOfItem(it) }
                val material = if (reading) input.materialId?.takeIf { store.materialExists(it) } else null
                val target = TimeTarget(input.source.toSource(), topic, material)
                store.write { engine.activity(this, target, settings.limits) }
            }
            Result.Ok(EmptyOutput())
        }
    }

    override suspend fun leave(input: TimeLeaveInput): Result<EmptyOutput> = when (
        val result = change(input.workspaceId) { writer, engine, limits ->
            engine.leave(writer, input.source.toSource(), input.materialId, limits)
        }
    ) {
        is Result.Ok -> Result.Ok(EmptyOutput())
        is Result.Fail -> result
    }

    override suspend fun blur(): Result<EmptyOutput> =
        everywhere { writer, engine, limits -> engine.blur(writer, limits) }

    override suspend fun tick(): Result<EmptyOutput> =
        everywhere { writer, engine, limits -> engine.tick(writer, limits) }

    override suspend fun acceptMissed(input: WorkspaceOnlyInput): Result<TimeState> =
        change(input.workspaceId) { writer, engine, _ -> engine.acceptMissed(writer) }

    override suspend fun dismissMissed(input: WorkspaceOnlyInput): Result<TimeState> =
        change(input.workspaceId) { _, engine, _ -> engine.dismissMissed() }

    override suspend fun shutdown(input: WorkspaceOnlyInput): Result<EmptyOutput> =
        when (val result = engines.shutdown(input.workspaceId)) {
            is Result.Ok -> Result.Ok(EmptyOutput())
            is Result.Fail -> result
        }
}

private fun ActivitySource.toSource(): TimeSource = when (this) {
    ActivitySource.CARDS -> TimeSource.CARDS
    ActivitySource.PRACTICE -> TimeSource.PRACTICE
    ActivitySource.READING -> TimeSource.READING
}
