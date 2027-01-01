/*
 * Filename: planning/BoardService.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.BoardApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.PlanningWriter

private const val NO_LANE = "Esta raia não existe mais."
private const val NO_TASK = "Esta tarefa não existe mais."
private const val LAST_LANE = "O assunto precisa de ao menos uma raia."
private const val ANCHOR_LANE = "A tarefa de referência não está na raia pedida."
private const val ANCHOR_SELF = "Uma tarefa não pode ser posta antes ou depois de si mesma."
private const val BAD_ORDER = "Informe cada tarefa uma só vez."
private const val SAME_BOARD = "A tarefa já está nesse quadro."
private const val BAD_LANE_ORDER = "Informe cada raia uma só vez."
private const val ONE_BOARD = "As raias precisam ser do mesmo quadro."
private const val NOT_IN_LANE = "Alguma tarefa não está nesta raia."
private const val NOT_ARCHIVED = "Esta tarefa não está arquivada."
private const val NO_DESTINATION = "Escolha para qual raia vão as tarefas."

/** The use cases of the lanes and tasks of a subject. */
@Suppress("TooManyFunctions") // one function per thing the person can do with a board
internal class BoardService(private val session: PlanningSession, private val ids: IdSource) : BoardApi {
    override suspend fun addLane(subjectUid: String, title: String, state: LaneState): Result<PlanView> =
        session.titled(title, "à raia") { name ->
            session.changing { now ->
                requireSubject(subjectUid)
                val rank = BoardRules.lastLaneRank(rows(), subjectUid)
                insertLane(LaneRow(ids.newId(), subjectUid, name, state, rank), now)
            }
        }

    override suspend fun renameLane(laneUid: String, title: String): Result<PlanView> =
        session.titled(title, "à raia") { name ->
            session.changing {
                requireLane(laneUid)
                renameLane(laneUid, name)
            }
        }

    override suspend fun setLaneState(laneUid: String, state: LaneState): Result<PlanView> = session.changing {
        requireLane(laneUid)
        saveLaneState(laneUid, state)
    }

    override suspend fun moveLane(laneUid: String, up: Boolean): Result<PlanView> = session.changing {
        val lane = requireLane(laneUid)
        BoardRules.movedLane(rows(), lane, up).forEach { (uid, rank) -> saveLaneRank(uid, rank) }
    }

    override suspend fun deleteLane(laneUid: String, destinationUid: String?): Result<PlanView> =
        session.changing { now ->
            val lane = requireLane(laneUid)
            val board = BoardRules.board(rows(), lane.subjectUid)
            if (board.size < 2) refuse(ErrorCode.VALIDATION_ERROR, LAST_LANE)
            val tasks = board.first { it.uid == laneUid }.tasks
            if (tasks.isNotEmpty()) {
                val destination = board.firstOrNull { it.uid == destinationUid && it.uid != laneUid }
                    ?: refuse(ErrorCode.VALIDATION_ERROR, NO_DESTINATION)
                tasks.forEach { place(it.uid, lane.subjectUid, destination.uid) }
            }
            deleteLane(laneUid, now)
        }

    override suspend fun createTask(draft: TaskDraft): Result<PlanView> = writing(draft) { title, task ->
        session.changing { now ->
            requireLaneOf(draft)
            requireParent(draft, null)
            val uid = ids.newId()
            val rank = BoardRules.lastTaskRank(rows(), draft.laneUid)
            insertTask(TaskRow(uid, draft.subjectUid, draft.laneUid, title, rank, notes = task.notes), now)
            saveMarks(uid, task.markers, now)
            saveTags(uid, task.tags, now)
        }
    }

    override suspend fun editTask(taskUid: String, draft: TaskDraft): Result<PlanView> =
        writing(draft) { title, checked ->
            session.changing { now ->
                val task = requireTask(taskUid)
                requireLaneOf(draft)
                // A parent that is already there stays, even if another device made it unusable meanwhile.
                if (draft.parentUid != task.notes.parentUid) requireParent(draft, taskUid)
                if (task.title != title) renameTask(taskUid, title)
                if (task.notes != checked.notes) saveNotes(taskUid, checked.notes)
                if (task.subjectUid != draft.subjectUid || shownLane(task) != draft.laneUid) {
                    place(taskUid, draft.subjectUid, draft.laneUid)
                }
                saveMarks(taskUid, checked.markers, now)
                saveTags(taskUid, checked.tags, now)
            }
        }

    /** Runs [action] once the title and the details of a draft are ones a task may have. */
    private suspend fun writing(
        draft: TaskDraft,
        action: suspend (title: String, task: CheckedTask) -> Result<PlanView>,
    ): Result<PlanView> = session.titled(draft.title, "à tarefa") { title ->
        when (val task = checked(draft)) {
            is Result.Fail -> task
            is Result.Ok -> action(title, task.data)
        }
    }

    override suspend fun moveTask(taskUid: String, laneUid: String): Result<PlanView> = session.changing {
        val task = requireTask(taskUid)
        requireLaneOf(TaskDraft(task.subjectUid, laneUid, task.title))
        if (shownLane(task) != laneUid) place(taskUid, task.subjectUid, laneUid)
    }

    override suspend fun deleteTask(taskUid: String): Result<PlanView> = session.changing { now ->
        requireTask(taskUid)
        deleteTask(taskUid, now)
    }

    /** Puts a task at the end of a lane. */
    private fun PlanningWriter.place(taskUid: String, subjectUid: String, laneUid: String) {
        val task = rows().tasks.first { it.uid == taskUid }
        renumber(task, subjectUid)
        saveTaskPlace(taskUid, subjectUid, laneUid, BoardRules.lastTaskRank(rows(), laneUid))
    }

    /** On another board the card gets a new number; the one it leaves behind still finds it. */
    private fun PlanningWriter.renumber(task: TaskRow, subjectUid: String) {
        val number = task.number
        if (task.subjectUid != subjectUid && number != null) {
            saveNumber(task.uid, null, task.former + CardPlace(task.subjectUid, number))
        }
    }

    /** The lane a task appears in. */
    private fun PlanningWriter.shownLane(task: TaskRow): String? =
        BoardRules.board(rows(), task.subjectUid).firstOrNull { lane -> lane.tasks.any { it.uid == task.uid } }?.uid

    private fun PlanningWriter.requireLane(laneUid: String): LaneRow =
        BoardRules.lane(rows(), laneUid) ?: refuse(ErrorCode.VALIDATION_ERROR, NO_LANE)

    private fun PlanningWriter.requireLaneOf(draft: TaskDraft) {
        if (requireLane(draft.laneUid).subjectUid != draft.subjectUid) refuse(ErrorCode.VALIDATION_ERROR, NO_LANE)
    }

    private fun PlanningWriter.requireTask(taskUid: String): TaskRow =
        BoardRules.task(rows(), taskUid) ?: refuse(ErrorCode.VALIDATION_ERROR, NO_TASK)

    override suspend fun addTasks(drafts: List<TaskDraft>, place: TaskPlace): Result<TasksAdded> {
        if (drafts.isEmpty() || drafts.size > MAX_TASKS_AT_ONCE) {
            return fail(ErrorCode.VALIDATION_ERROR, "Informe de 1 a $MAX_TASKS_AT_ONCE tarefas.")
        }
        val details = when (val checked = checkedBatch(drafts)) {
            is Result.Fail -> return checked
            is Result.Ok -> checked.data
        }
        val uids = drafts.map { ids.newId() }
        return session.changing { now ->
            drafts.forEach {
                requireLaneOf(it)
                requireParent(it, null)
            }
            val anchor = place.anchorUid?.let {
                BoardRules.task(rows(), it)?.laneUid
                    ?: refuse(ErrorCode.VALIDATION_ERROR, ANCHOR_LANE)
            }
            if (anchor != null && drafts.any { it.laneUid != anchor }) refuse(ErrorCode.VALIDATION_ERROR, ANCHOR_LANE)
            insertBatch(drafts, details, uids, place, now)
        }.let { answer ->
            when (answer) {
                is Result.Fail -> answer
                is Result.Ok -> Result.Ok(TasksAdded(answer.data, uids), answer.warnings)
            }
        }
    }

    /** The titles and details of a batch, or the first thing wrong in it. */
    private fun checkedBatch(drafts: List<TaskDraft>): Result<List<Pair<String, CheckedTask>>> {
        val checked = drafts.mapIndexed { index, draft ->
            val title = session.checkedTitle(draft.title, "à tarefa", "tasks[$index].title")
            val details = checked(draft)
            when {
                title is Result.Fail -> title
                details is Result.Fail -> details
                else -> Result.Ok((title as Result.Ok).data to (details as Result.Ok).data)
            }
        }
        return checked.firstOrNull { it is Result.Fail }
            ?.let { it as Result.Fail }
            ?: Result.Ok(checked.map { (it as Result.Ok).data })
    }

    override suspend fun placeTask(taskUid: String, laneUid: String?, place: TaskPlace): Result<PlanView> =
        session.changing {
            val task = requireTask(taskUid)
            val lane = laneUid ?: shownLane(task) ?: task.laneUid
            requireLaneOf(TaskDraft(task.subjectUid, lane, task.title))
            if (place.anchorUid == taskUid) refuse(ErrorCode.VALIDATION_ERROR, ANCHOR_SELF)
            val others = inOrder(lane).filter { it.uid != taskUid }
            val rank = TaskRanks.slots(others, place, 1)?.single() ?: refuse(ErrorCode.VALIDATION_ERROR, ANCHOR_LANE)
            saveTaskPlace(taskUid, task.subjectUid, lane, rank)
        }

    override suspend fun moveTaskToBoard(taskUid: String, laneUid: String, place: TaskPlace): Result<PlanView> =
        session.changing {
            val task = requireTask(taskUid)
            val lane = requireLane(laneUid)
            if (lane.subjectUid == task.subjectUid) refuse(ErrorCode.VALIDATION_ERROR, SAME_BOARD)
            val children = rows().tasks.filter { !it.deleted && it.notes.parentUid == taskUid }
            val rank = TaskRanks.slots(inOrder(laneUid), place, 1)?.single()
                ?: refuse(ErrorCode.VALIDATION_ERROR, ANCHOR_LANE)
            val states = rows().lanes.associate { it.uid to it.state }
            val board = BoardRules.board(rows(), lane.subjectUid)
            renumber(task, lane.subjectUid)
            saveTaskPlace(taskUid, lane.subjectUid, laneUid, rank)
            if (task.notes.parentUid != null) saveNotes(taskUid, task.notes.copy(parentUid = null))
            // Each subtask keeps the state of its column, when the other board has one.
            children.sortedBy { it.rank }.forEach { child ->
                val state = states[child.laneUid]
                place(child.uid, lane.subjectUid, board.firstOrNull { it.state == state }?.uid ?: laneUid)
            }
        }

    override suspend fun reorderTasks(laneUid: String, taskUids: List<String>): Result<PlanView> = session.changing {
        val lane = requireLane(laneUid)
        if (taskUids.isEmpty() || taskUids.toSet().size != taskUids.size) refuse(ErrorCode.VALIDATION_ERROR, BAD_ORDER)
        val order = inOrder(laneUid)
        val byUid = order.associateBy { it.uid }
        if (taskUids.any { it !in byUid }) refuse(ErrorCode.VALIDATION_ERROR, NOT_IN_LANE)
        val places = order.filter { it.uid in taskUids }.map { it.rank }
        taskUids.forEachIndexed { at, uid ->
            if (byUid.getValue(uid).rank != places[at]) saveTaskPlace(uid, lane.subjectUid, laneUid, places[at])
        }
    }

    override suspend fun archiveTask(taskUid: String): Result<PlanView> = session.changing { now ->
        requireTask(taskUid)
        rows().tasks.filter { !it.deleted && it.notes.parentUid == taskUid }.forEach { deleteTask(it.uid, now) }
        deleteTask(taskUid, now)
    }

    override suspend fun labelTasks(changes: List<TaskLabels>): Result<PlanView> {
        val checked = changes.map { change ->
            val draft = TaskDraft("", "", "", tags = change.tags.orEmpty())
            when (val result = checked(draft)) {
                is Result.Fail -> return result
                is Result.Ok -> change to result.data.tags
            }
        }
        return session.changing { now ->
            checked.forEach { (change, tags) ->
                requireTask(change.taskUid)
                change.markers?.let { saveMarks(change.taskUid, it, now) }
                if (change.tags != null) saveTags(change.taskUid, tags, now)
            }
        }
    }

    override suspend fun archiveTasks(taskUids: List<String>): Result<PlanView> = session.changing { now ->
        taskUids.forEach { requireTask(it) }
        val wanted = taskUids.toSet()
        rows().tasks.filter { !it.deleted && (it.uid in wanted || it.notes.parentUid in wanted) }
            .forEach { deleteTask(it.uid, now) }
    }

    override suspend fun reorderLanes(laneUids: List<String>): Result<PlanView> = session.changing {
        if (laneUids.isEmpty() || laneUids.toSet().size != laneUids.size) {
            refuse(ErrorCode.VALIDATION_ERROR, BAD_LANE_ORDER)
        }
        val lanes = laneUids.map { requireLane(it) }
        val subject = lanes.first().subjectUid
        if (lanes.any { it.subjectUid != subject }) refuse(ErrorCode.VALIDATION_ERROR, ONE_BOARD)
        val board = BoardRules.board(rows(), subject)
        val places = board.filter { it.uid in laneUids }.map { view -> lanes.first { it.uid == view.uid }.rank }
        laneUids.forEachIndexed { at, uid -> if (lanes[at].rank != places[at]) saveLaneRank(uid, places[at]) }
    }

    override suspend fun restoreTask(taskUid: String): Result<Restored> {
        val uid = ids.newId()
        val children = mutableMapOf<String, String>()
        return session.changing({ children.entries.associate { it.value to it.key } + (uid to taskUid) }) { now ->
            val rows = rows()
            val old =
                rows.tasks.firstOrNull { it.uid == taskUid && it.deleted }
                    ?: refuse(ErrorCode.VALIDATION_ERROR, NOT_ARCHIVED)
            requireSubject(old.subjectUid)
            val parent = old.notes.parentUid?.takeIf { BoardRules.task(rows, it) != null }
            val lane = restoreLane(old)
            copyTask(old, uid, lane, BoardRules.lastTaskRank(rows(), lane), parent, now)
            rows.tasks.filter { it.deleted && it.notes.parentUid == taskUid }.forEach { child ->
                val own = ids.newId().also { children[child.uid] = it }
                val childLane = restoreLane(child)
                copyTask(child, own, childLane, BoardRules.lastTaskRank(rows(), childLane), uid, now)
            }
        }.let { answer ->
            when (answer) {
                is Result.Fail -> answer
                is Result.Ok -> Result.Ok(Restored(answer.data, uid), answer.warnings)
            }
        }
    }

    /** The lane a copy of an archived task goes to: its own while it is there, else the first of its board. */
    private fun PlanningWriter.restoreLane(old: TaskRow): String =
        BoardRules.lane(rows(), old.laneUid)?.uid ?: BoardRules.lanes(rows(), old.subjectUid).first().uid

    /** The tasks of a lane in order; when two share a rank (two devices placed them), all are numbered again first. */
    private fun PlanningWriter.inOrder(laneUid: String): List<TaskRow> {
        val tasks = rows().laneTasks(laneUid)
        if (tasks.zipWithNext().all { (a, b) -> a.rank < b.rank }) return tasks
        var rank: String? = null
        return tasks.map { task ->
            val next = Ranks.between(rank, null).also { rank = it }
            saveTaskPlace(task.uid, task.subjectUid, laneUid, next)
            task.copy(rank = next)
        }
    }

    /** Writes the tasks of a batch, lane by lane, in the order given, at [place]. */
    private fun PlanningWriter.insertBatch(
        drafts: List<TaskDraft>,
        details: List<Pair<String, CheckedTask>>,
        uids: List<String>,
        place: TaskPlace,
        now: String,
    ) {
        drafts.indices.groupBy { drafts[it].laneUid }.forEach { (laneUid, indexes) ->
            val ranks = TaskRanks.slots(inOrder(laneUid), place, indexes.size)
                ?: refuse(ErrorCode.VALIDATION_ERROR, ANCHOR_LANE)
            indexes.forEachIndexed { at, index ->
                val (title, task) = details[index]
                val draft = drafts[index]
                insertTask(TaskRow(uids[index], draft.subjectUid, laneUid, title, ranks[at], notes = task.notes), now)
                saveMarks(uids[index], task.markers, now)
                saveTags(uids[index], task.tags, now)
            }
        }
    }
}
