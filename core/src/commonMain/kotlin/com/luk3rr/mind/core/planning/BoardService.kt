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
import com.luk3rr.mind.core.store.PlanningWriter

private const val NO_LANE = "Esta raia não existe mais."
private const val NO_TASK = "Esta tarefa não existe mais."
private const val LAST_LANE = "O assunto precisa de ao menos uma raia."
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
        saveTaskPlace(taskUid, subjectUid, laneUid, BoardRules.lastTaskRank(rows(), laneUid))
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
}
