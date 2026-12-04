/*
 * Filename: ScriptedPlanning.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.PlanningApi
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.planning.AdvanceUndo
import com.luk3rr.mind.core.planning.Advanced
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView

/** A planning kept in memory: enough of the queue for the screens; the real rules are tested in the core. */
class ScriptedPlanning(
    vararg subjects: Pair<String, Int?>,
    var writable: Boolean = true,
    var failLoad: Boolean = false,
    var failAdvance: Boolean = false,
) : PlanningApi {
    private var queue = subjects.mapIndexed { index, (title, days) -> SubjectView("s$index", title, days, index == 0) }

    private fun plan() = PlanView(queue, writable)

    override suspend fun load(): Result<PlanView> =
        if (failLoad) fail(ErrorCode.OPEN_FAILED, "Disco ilegível.") else Result.Ok(plan())

    override suspend fun createSubject(title: String): Result<PlanView> {
        if (title.length > MAX_TITLE) {
            return fail(ErrorCode.VALIDATION_ERROR, "Nome longo.", listOf(FieldError("title", "Use um nome curto.")))
        }
        queue = queue + SubjectView("s${queue.size}", title, null, queue.isEmpty())
        return Result.Ok(plan())
    }

    override suspend fun advance(): Result<Advanced> {
        if (failAdvance) return fail(ErrorCode.OPEN_FAILED, "Disco cheio.")
        val at = queue.indexOfFirst { it.current }
        val left = queue[at]
        queue = queue.mapIndexed { index, subject ->
            val seen = if (index == at) 0 else subject.daysSinceSeen
            subject.copy(current = index == (at + 1) % queue.size, daysSinceSeen = seen)
        }
        return Result.Ok(Advanced(plan(), AdvanceUndo(left.uid, left.title, left.daysSinceSeen?.toString())))
    }

    override suspend fun undoAdvance(undo: AdvanceUndo): Result<PlanView> {
        queue = queue.map {
            val left = it.uid == undo.subjectUid
            it.copy(current = left, daysSinceSeen = if (left) undo.seenAt?.toInt() else it.daysSinceSeen)
        }
        return Result.Ok(plan())
    }
}

private const val MAX_TITLE = 40
