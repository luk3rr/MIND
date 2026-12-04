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
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeStartInput
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.time.TimeEngine
import com.luk3rr.mind.core.time.TimeEngines
import kotlinx.coroutines.flow.Flow

/** The study timer over the open workspaces. Every call needs a workspace the app may write. */
internal class TimeApiImpl(private val engines: TimeEngines) : TimeApi {
    override val changes: Flow<TimeState> = engines.changes

    /** Runs one change of the timer in a transaction and answers the state that results. */
    private suspend fun change(workspaceId: Int, step: (WorkspaceWriter, TimeEngine, Int) -> Unit) =
        engines.run(workspaceId) { store, engine, settings ->
            store.write { step(this, engine, settings.idleSeconds) }
            Result.Ok(engines.stateOf(store, engine, settings))
        }

    override suspend fun state(input: WorkspaceOnlyInput): Result<TimeState> =
        change(input.workspaceId) { writer, engine, idle -> engine.expire(writer, idle) }

    override suspend fun start(input: TimeStartInput): Result<TimeState> =
        engines.run(input.workspaceId) { store, engine, settings ->
            if (input.topicId != null && engine.status == TimeStatus.IDLE &&
                !store.topicExists(input.topicId)
            ) {
                return@run fail(ErrorCode.TOPIC_NOT_FOUND, "Tópico não encontrado.")
            }
            store.write { engine.start(this, input.topicId, settings.idleSeconds) }
            Result.Ok(engines.stateOf(store, engine, settings))
        }

    override suspend fun pause(input: WorkspaceOnlyInput): Result<TimeState> =
        change(input.workspaceId) { writer, engine, _ -> engine.pause(writer) }

    override suspend fun resume(input: WorkspaceOnlyInput): Result<TimeState> =
        change(input.workspaceId) { writer, engine, _ -> engine.resume(writer) }

    override suspend fun stop(input: WorkspaceOnlyInput): Result<TimeState> =
        change(input.workspaceId) { writer, engine, _ -> engine.stop(writer) }

    override suspend fun activity(input: TimeActivityInput): Result<EmptyOutput> =
        engines.run(input.workspaceId) { store, engine, settings ->
            if (settings.autoEnabled) {
                val topic = if (input.source !=
                    ActivitySource.READING
                ) {
                    input.itemId?.let { store.topicOfItem(it) }
                } else {
                    null
                }
                val material =
                    if (input.source ==
                        ActivitySource.READING
                    ) {
                        input.materialId?.takeIf { store.materialExists(it) }
                    } else {
                        null
                    }
                store.write { engine.activity(this, input.source.toSource(), topic, material, settings.idleSeconds) }
            }
            Result.Ok(EmptyOutput())
        }

    override suspend fun blur(input: WorkspaceOnlyInput): Result<EmptyOutput> =
        engines.run(input.workspaceId) { store, engine, settings ->
            store.write { engine.blur(this, settings.idleSeconds) }
            Result.Ok(EmptyOutput())
        }

    override suspend fun tick(input: WorkspaceOnlyInput): Result<EmptyOutput> =
        engines.run(input.workspaceId) { store, engine, settings ->
            store.write { engine.tick(this, settings.idleSeconds) }
            Result.Ok(EmptyOutput())
        }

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
