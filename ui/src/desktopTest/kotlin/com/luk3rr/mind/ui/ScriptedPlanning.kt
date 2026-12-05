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
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.LinkedWorkspace
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.planning.TaskView

/** A planning kept in memory: enough of the queue for the screens; the real rules are tested in the core. */
@Suppress("TooManyFunctions") // one function per function of the port
class ScriptedPlanning(
    vararg subjects: Pair<String, Int?>,
    var writable: Boolean = true,
    var failLoad: Boolean = false,
    var failAdvance: Boolean = false,
) : PlanningApi {
    private var concluded = emptyList<SubjectView>()
    var folded = false
    val linked = mutableListOf<Pair<String, Int?>>()
    private var queue = subjects.mapIndexed { index, (title, days) ->
        SubjectView("s$index", title, days, index == 0, lanes = startingLanes("s$index"))
    }

    private fun plan() = PlanView(queue, writable, concluded, folded)

    private fun done(): Result<PlanView> = Result.Ok(plan())

    override suspend fun load(): Result<PlanView> =
        if (failLoad) fail(ErrorCode.OPEN_FAILED, "Disco ilegível.") else Result.Ok(plan())

    override suspend fun createSubject(title: String): Result<PlanView> {
        if (title.length > MAX_TITLE) {
            return fail(ErrorCode.VALIDATION_ERROR, "Nome longo.", listOf(FieldError("title", "Use um nome curto.")))
        }
        val uid = "s${queue.size}"
        queue = queue + SubjectView(uid, title, null, queue.isEmpty(), lanes = startingLanes(uid))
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

    private fun edit(uid: String, block: (SubjectView) -> SubjectView): Result<PlanView> {
        queue = queue.map { if (it.uid == uid) block(it) else it }
        return done()
    }

    override suspend fun makeCurrent(subjectUid: String): Result<PlanView> {
        queue = queue.map { it.copy(current = it.uid == subjectUid) }
        return done()
    }

    override suspend fun renameSubject(subjectUid: String, title: String): Result<PlanView> {
        if (title.isBlank()) return fail(ErrorCode.VALIDATION_ERROR, "Dê um nome ao assunto.")
        return edit(subjectUid) { it.copy(title = title) }
    }

    override suspend fun moveSubject(subjectUid: String, up: Boolean): Result<PlanView> {
        val from = queue.indexOfFirst { it.uid == subjectUid }
        queue = queue.toMutableList().apply { add(if (up) from - 1 else from + 1, removeAt(from)) }
        return done()
    }

    override suspend fun completeSubject(subjectUid: String): Result<PlanView> {
        val leaving = queue.first { it.uid == subjectUid }
        remove(subjectUid)
        concluded = concluded + leaving.copy(current = false)
        return done()
    }

    override suspend fun returnSubject(subjectUid: String): Result<PlanView> {
        val back = concluded.first { it.uid == subjectUid }
        concluded = concluded - back
        queue = queue + back.copy(current = queue.isEmpty())
        return done()
    }

    override suspend fun deleteSubject(subjectUid: String): Result<PlanView> {
        remove(subjectUid)
        return done()
    }

    private fun remove(uid: String) {
        val at = queue.indexOfFirst { it.uid == uid }
        val wasCurrent = queue[at].current
        queue = queue.filter { it.uid != uid }
        if (wasCurrent && queue.isNotEmpty()) {
            queue = queue.mapIndexed { index, subject -> subject.copy(current = index == at % queue.size) }
        }
    }

    override suspend fun linkWorkspace(subjectUid: String, workspaceId: Int?): Result<PlanView> {
        linked += subjectUid to workspaceId
        return edit(subjectUid) { it.copy(workspace = workspaceId?.let { id -> LinkedWorkspace(id, "Biologia") }) }
    }

    override suspend fun foldBand(collapsed: Boolean): Result<PlanView> {
        folded = collapsed
        return done()
    }

    private var made = 0

    private fun lanes(change: (List<LaneView>) -> List<LaneView>): Result<PlanView> {
        queue = queue.map { it.copy(lanes = change(it.lanes)) }
        return done()
    }

    private fun lane(uid: String, change: (LaneView) -> LaneView) = lanes { board ->
        board.map { if (it.uid == uid) change(it) else it }
    }

    private fun tasks() = queue.flatMap { it.tasks }

    private fun without(taskUid: String) = lanes { board ->
        board.map { lane -> lane.copy(tasks = lane.tasks.filter { it.uid != taskUid }) }
    }

    private fun put(task: TaskView) = lane(task.laneUid) { it.copy(tasks = it.tasks + task) }

    override suspend fun addLane(subjectUid: String, title: String, state: LaneState): Result<PlanView> =
        edit(subjectUid) { it.copy(lanes = it.lanes + LaneView("$subjectUid-l${it.lanes.size}", title, state)) }

    override suspend fun renameLane(laneUid: String, title: String): Result<PlanView> {
        if (title.isBlank()) return fail(ErrorCode.VALIDATION_ERROR, "Dê um nome à raia.")
        return lane(laneUid) { it.copy(title = title) }
    }

    override suspend fun setLaneState(laneUid: String, state: LaneState): Result<PlanView> =
        lane(laneUid) { it.copy(state = state) }

    override suspend fun moveLane(laneUid: String, up: Boolean): Result<PlanView> = lanes { board ->
        val from = board.indexOfFirst { it.uid == laneUid }
        if (from < 0) board else board.toMutableList().apply { add(if (up) from - 1 else from + 1, removeAt(from)) }
    }

    override suspend fun deleteLane(laneUid: String, destinationUid: String?): Result<PlanView> {
        val moving = queue.flatMap { it.lanes }.first { it.uid == laneUid }.tasks
        lanes { board -> board.filter { it.uid != laneUid } }
        moving.forEach { put(it.copy(laneUid = checkNotNull(destinationUid))) }
        return done()
    }

    override suspend fun createTask(draft: TaskDraft): Result<PlanView> =
        put(TaskView("t${made++}", draft.subjectUid, draft.laneUid, draft.title))

    override suspend fun editTask(taskUid: String, draft: TaskDraft): Result<PlanView> {
        without(taskUid)
        return put(TaskView(taskUid, draft.subjectUid, draft.laneUid, draft.title))
    }

    override suspend fun moveTask(taskUid: String, laneUid: String): Result<PlanView> {
        val task = tasks().first { it.uid == taskUid }
        without(taskUid)
        return put(task.copy(laneUid = laneUid))
    }

    override suspend fun deleteTask(taskUid: String): Result<PlanView> = without(taskUid)
}

/** The three lanes of a new subject, named `<subject>-l0` to `-l2`. */
private fun startingLanes(subject: String) = listOf(
    LaneView("$subject-l0", "A fazer", LaneState.TODO),
    LaneView("$subject-l1", "Fazendo", LaneState.DOING),
    LaneView("$subject-l2", "Feito", LaneState.DONE),
)

private const val MAX_TITLE = 40
