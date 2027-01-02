/*
 * Filename: TimeApiImpl.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.BookActivityInput
import com.luk3rr.mind.core.contract.DocumentTimeInput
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
import com.luk3rr.mind.core.store.SessionWriter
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
    private suspend fun change(workspaceId: Int, step: (SessionWriter, TimeEngine, TimeLimits) -> Unit) =
        engines.run(workspaceId) { store, engine, settings ->
            store.write { step(this, engine, settings.limits) }
            Result.Ok(engines.stateOf(store, engine, settings))
        }

    /** Runs one step on every timer there is, each in its own workspace. */
    private suspend fun everywhere(step: (SessionWriter, TimeEngine, TimeLimits) -> Unit): Result<EmptyOutput> {
        var failed: Result.Fail? = null
        engines.ids.forEach { id ->
            val result = change(id, step)
            if (result is Result.Fail) failed = result
        }
        return failed ?: Result.Ok(EmptyOutput())
    }

    override suspend fun state(input: WorkspaceOnlyInput): Result<TimeState> {
        engines.onBooks { writer, engine, limits -> engine.expire(writer, limits) }
        return change(input.workspaceId) { writer, engine, limits -> engine.expire(writer, limits) }
    }

    override suspend fun start(input: TimeStartInput): Result<TimeState> {
        takeOver(input.workspaceId)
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
        onTimerInUse(input.workspaceId) { writer, engine, limits -> engine.pause(writer, limits) }

    override suspend fun resume(input: WorkspaceOnlyInput): Result<TimeState> {
        if (engines.bookInUse != null) engines.yieldAllBut(null) else takeOver(input.workspaceId)
        return onTimerInUse(input.workspaceId) { writer, engine, limits -> engine.resume(writer, limits) }
    }

    override suspend fun stop(input: WorkspaceOnlyInput): Result<TimeState> =
        onTimerInUse(input.workspaceId) { writer, engine, limits -> engine.stop(writer, limits) }

    override suspend fun activity(input: TimeActivityInput): Result<EmptyOutput> {
        takeOver(input.workspaceId)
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

    override suspend fun leave(input: TimeLeaveInput): Result<EmptyOutput> {
        val target = TimeTarget(input.source.toSource(), materialId = input.materialId)
        val result = change(input.workspaceId) { writer, engine, limits -> engine.leave(writer, target, limits) }
        return result.empty()
    }

    override suspend fun bookActivity(input: BookActivityInput): Result<EmptyOutput> {
        if (!countsOnBooks(input.workspaceId) || engines.manualRunning) return Result.Ok(EmptyOutput())
        engines.yieldAllBut(null)
        val target = TimeTarget(TimeSource.READING, bookUid = input.bookUid)
        val result = engines.onBooks(starts = true) { writer, engine, limits ->
            engine.activity(writer, target, limits)
        }
        if (result is Result.Ok) engines.onBook = true
        return result.empty()
    }

    override suspend fun leaveBook(bookUid: String): Result<EmptyOutput> {
        val target = TimeTarget(TimeSource.READING, bookUid = bookUid)
        return engines.onBooks { writer, engine, limits -> engine.leave(writer, target, limits) }.empty()
    }

    override suspend fun bookState(): TimeState {
        engines.onBooks { writer, engine, limits -> engine.expire(writer, limits) }
        return engines.bookState()
    }

    override suspend fun documentSeconds(input: DocumentTimeInput): Result<Int> {
        input.bookUid?.let { return Result.Ok(engines.bookSeconds(it)) }
        val material = checkNotNull(input.materialId)
        return engines.run(checkNotNull(input.workspaceId)) { store, engine, _ ->
            Result.Ok(engines.materialSeconds(store, engine, material))
        }
    }

    override suspend fun answerBookMissed(count: Boolean): Result<EmptyOutput> = engines.onBooks { writer, engine, _ ->
        if (count) engine.acceptMissed(writer) else engine.dismissMissed()
    }.empty()

    override suspend fun blur(): Result<EmptyOutput> {
        val books = engines.onBooks { writer, engine, limits -> engine.blur(writer, limits) }
        val workspaces = everywhere { writer, engine, limits -> engine.blur(writer, limits) }
        return if (books is Result.Fail) books else workspaces
    }

    override suspend fun tick(): Result<EmptyOutput> {
        val books = engines.onBooks { writer, engine, limits -> engine.tick(writer, limits) }
        val workspaces = everywhere { writer, engine, limits -> engine.tick(writer, limits) }
        return if (books is Result.Fail) books else workspaces
    }

    override suspend fun acceptMissed(input: WorkspaceOnlyInput): Result<TimeState> {
        answerBookMissed(true)
        return change(input.workspaceId) { writer, engine, _ -> engine.acceptMissed(writer) }
    }

    override suspend fun dismissMissed(input: WorkspaceOnlyInput): Result<TimeState> {
        answerBookMissed(false)
        return change(input.workspaceId) { _, engine, _ -> engine.dismissMissed() }
    }

    override suspend fun shutdown(input: WorkspaceOnlyInput): Result<EmptyOutput> =
        when (val result = engines.shutdown(input.workspaceId)) {
            is Result.Ok -> Result.Ok(EmptyOutput())
            is Result.Fail -> result
        }

    /** The person turned to this workspace: what runs elsewhere, a book included, stops. */
    private suspend fun takeOver(workspaceId: Int) {
        engines.yieldAllBut(workspaceId)
        engines.onBooks { writer, engine, limits -> engine.yield(writer, limits) }
        engines.onBook = false
    }

    /** Runs [step] on the timer the screen of a workspace is showing, which may be the one of the books. */
    private suspend fun onTimerInUse(
        workspaceId: Int,
        step: (SessionWriter, TimeEngine, TimeLimits) -> Unit,
    ): Result<TimeState> {
        if (engines.bookInUse == null) return change(workspaceId, step)
        val result = engines.onBooks(step = step)
        if (result is Result.Fail) return result
        return change(workspaceId) { writer, engine, limits -> engine.expire(writer, limits) }
    }

    /** Whether reading a book is counted: the workspace around, when there is one, may have turned that off. */
    private suspend fun countsOnBooks(workspaceId: Int?): Boolean {
        if (workspaceId == null) return true
        var counts = true
        engines.run(workspaceId) { _, _, settings ->
            counts = settings.autoEnabled
            Result.Ok(Unit)
        }
        return counts
    }
}

private fun <T> Result<T>.empty(): Result<EmptyOutput> = when (this) {
    is Result.Ok -> Result.Ok(EmptyOutput())
    is Result.Fail -> this
}

private fun ActivitySource.toSource(): TimeSource = when (this) {
    ActivitySource.CARDS -> TimeSource.CARDS
    ActivitySource.PRACTICE -> TimeSource.PRACTICE
    ActivitySource.READING -> TimeSource.READING
}
