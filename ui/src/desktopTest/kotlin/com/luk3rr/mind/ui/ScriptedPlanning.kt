/*
 * Filename: ScriptedPlanning.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.PlanningApi
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.planning.AdvanceUndo
import com.luk3rr.mind.core.planning.Advanced
import com.luk3rr.mind.core.planning.CardHistory
import com.luk3rr.mind.core.planning.DueView
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.LinkedWorkspace
import com.luk3rr.mind.core.planning.MarkerView
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.PlanningCounts
import com.luk3rr.mind.core.planning.PlanningImport
import com.luk3rr.mind.core.planning.PlanningImported
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.planning.TaskPlace
import com.luk3rr.mind.core.planning.TaskRef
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

    private var markers = listOf(MarkerView("m0", "Teoria"), MarkerView("m1", "Questões"))

    /** The last draft saved, as the screens wrote it. */
    var saved: TaskDraft? = null

    /** The collections the plan knows, and the subjects in each, by subject uid. */
    var collections = emptyList<com.luk3rr.mind.core.collections.CollectionRef>()

    fun place(subjectUid: String, collectionUid: String) {
        queue = queue.map {
            if (it.uid == subjectUid) it.copy(collectionUids = it.collectionUids + collectionUid) else it
        }
    }

    private fun plan() =
        PlanView(queue, writable, concluded, folded, markers, today = "1999-01-15", collections = collections)

    private fun done(): Result<PlanView> = Result.Ok(plan())

    /** The histories the screens are given. */
    var histories = emptyList<CardHistory>()

    override suspend fun cardHistories(from: String?, to: String?): Result<List<CardHistory>> = Result.Ok(histories)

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

    /** Why a backup is refused; `null` for backups that work. */
    var refuseBackup: String? = null

    override suspend fun backupFileName(): Result<String> = Result.Ok("mind-planejamento-1999-01-15.zip")

    override suspend fun exportBackup(sink: ByteSink): Result<EmptyOutput> {
        refuseBackup?.let { return fail(ErrorCode.OPEN_FAILED, it) }
        sink.write("zip".encodeToByteArray(), 3)
        return Result.Ok(EmptyOutput())
    }

    /** What a backup being examined holds. */
    var offered = PlanningImport("1999-01-10", PlanningCounts(1, 0, 2))
    val imports = mutableListOf<String>()

    override suspend fun prepareImport(source: ByteSource): Result<PlanningImport> {
        refuseBackup?.let { return fail(ErrorCode.ARCHIVE_INVALID, it) }
        imports += "prepare"
        return Result.Ok(offered)
    }

    override suspend fun confirmImport(): Result<PlanningImported> {
        imports += "confirm"
        queue = listOf(SubjectView("n0", "Química", null, true, lanes = startingLanes("n0")))
        failLoad = false
        return Result.Ok(PlanningImported(plan(), "/data/planning-backups/copy.zip".takeIf { offered.replaces }))
    }

    override suspend fun cancelImport(): Result<EmptyOutput> {
        imports += "cancel"
        return Result.Ok(EmptyOutput())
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

    override suspend fun setPrefix(subjectUid: String, prefix: String): Result<PlanView> {
        if (queue.any { it.uid != subjectUid && it.prefix == prefix }) {
            return fail(ErrorCode.VALIDATION_ERROR, "$prefix já é o prefixo de outro assunto.")
        }
        val wanted = prefix.takeIf { it.isNotBlank() }
        return edit(subjectUid) { subject ->
            var number = 0
            val lanes = subject.lanes.map { lane ->
                lane.copy(
                    tasks = lane.tasks.map { task ->
                        number++
                        task.copy(number = number, id = wanted?.let { "$it-$number" })
                    },
                )
            }
            subject.copy(prefix = wanted, lanes = lanes)
        }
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

    private fun written(uid: String, draft: TaskDraft): TaskView {
        saved = draft
        val parent = tasks().firstOrNull { it.uid == draft.parentUid }
        return TaskView(
            uid,
            draft.subjectUid,
            draft.laneUid,
            draft.title,
            markers = draft.markers,
            description = draft.description,
            tags = draft.tags,
            due = draft.due.ifEmpty { null }?.let { DueView(it, overdue = it < "2000") },
            parent = parent?.let { TaskRef(it.uid, it.title) },
            createdAt =
            tasks().firstOrNull { it.uid == uid }?.createdAt
                ?: "2026-01-01T00:00:${made.toString().padStart(2, '0')}",
        )
    }

    /** Puts the counts of the children on their parents. */
    private fun counted(): Result<PlanView> {
        val children = tasks().groupBy { it.parent?.uid }
        return lanes { board ->
            board.map { lane ->
                lane.copy(tasks = lane.tasks.map { it.copy(children = children[it.uid]?.size ?: 0) })
            }
        }
    }

    override suspend fun createTask(draft: TaskDraft): Result<PlanView> {
        put(written("t${made++}", draft))
        return counted()
    }

    override suspend fun editTask(taskUid: String, draft: TaskDraft): Result<PlanView> {
        if (draft.tags.any { it.length > 40 }) {
            return fail(ErrorCode.VALIDATION_ERROR, "Use até 40 caracteres em uma tag.")
        }
        val task = written(taskUid, draft)
        without(taskUid)
        put(task)
        return counted()
    }

    override suspend fun addMarker(title: String): Result<PlanView> {
        markers = markers + MarkerView("m${markers.size}", title)
        return done()
    }

    override suspend fun renameMarker(markerUid: String, title: String): Result<PlanView> {
        if (title.isBlank()) return fail(ErrorCode.VALIDATION_ERROR, "Dê um nome à categoria.")
        markers = markers.map { if (it.uid == markerUid) it.copy(title = title) else it }
        return done()
    }

    override suspend fun moveMarker(markerUid: String, up: Boolean): Result<PlanView> {
        val from = markers.indexOfFirst { it.uid == markerUid }
        markers = markers.toMutableList().apply { add(if (up) from - 1 else from + 1, removeAt(from)) }
        return done()
    }

    override suspend fun deleteMarker(markerUid: String): Result<PlanView> {
        markers = markers.filter { it.uid != markerUid }
        return done()
    }

    override suspend fun moveTask(taskUid: String, laneUid: String): Result<PlanView> {
        val task = tasks().first { it.uid == taskUid }
        without(taskUid)
        return put(task.copy(laneUid = laneUid))
    }

    /** The places asked for by dragging, in order. */
    val placed = mutableListOf<Pair<String, TaskPlace>>()

    override suspend fun placeTask(taskUid: String, laneUid: String?, place: TaskPlace): Result<PlanView> {
        placed += taskUid to place
        val task = tasks().first { it.uid == taskUid }
        val target = laneUid ?: task.laneUid
        without(taskUid)
        return lanes { board ->
            board.map { lane ->
                if (lane.uid != target) return@map lane
                val at = when (place) {
                    TaskPlace.Start -> 0
                    TaskPlace.End -> lane.tasks.size
                    is TaskPlace.After -> lane.tasks.indexOfFirst { it.uid == place.taskUid } + 1
                    is TaskPlace.Before -> lane.tasks.indexOfFirst { it.uid == place.taskUid }
                }
                lane.copy(tasks = lane.tasks.toMutableList().apply { add(at, task.copy(laneUid = target)) })
            }
        }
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
