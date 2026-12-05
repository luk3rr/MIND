/*
 * Filename: planning/DetailService.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.DetailApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.PlanningWriter

private const val NO_MARKER = "Este marcador não existe mais."
private const val NO_TASK = "Esta tarefa não existe mais."
private const val NO_REVIEW = "Esta tarefa não tem revisão pendente."
private const val NEW_REVIEW = "A tarefa já tem outra revisão anotada."

/** The use cases of the markers of what was done and of the reviews of tasks. */
internal class DetailService(private val session: PlanningSession, private val ids: IdSource) : DetailApi {
    override suspend fun addMarker(title: String): Result<PlanView> = session.titled(title, "ao marcador") { name ->
        session.changing { now ->
            insertMarker(MarkerRow(ids.newId(), name, BoardRules.lastMarkerRank(rows())), now)
        }
    }

    override suspend fun renameMarker(markerUid: String, title: String): Result<PlanView> =
        session.titled(title, "ao marcador") { name ->
            session.changing {
                requireMarker(markerUid)
                renameMarker(markerUid, name)
            }
        }

    override suspend fun moveMarker(markerUid: String, up: Boolean): Result<PlanView> = session.changing {
        requireMarker(markerUid)
        val ordered = BoardRules.markers(rows()).map { it.uid to it.rank }
        Ranks.moved(ordered, markerUid, up).forEach { (uid, rank) -> saveMarkerRank(uid, rank) }
    }

    override suspend fun deleteMarker(markerUid: String): Result<PlanView> = session.changing { now ->
        requireMarker(markerUid)
        deleteMarker(markerUid, now)
    }

    override suspend fun markReviewed(taskUid: String): Result<Reviewed> {
        var undo: ReviewUndo? = null
        val result = session.changing {
            val task = requireTask(taskUid)
            if (task.notes.review.isBlank()) refuse(ErrorCode.VALIDATION_ERROR, NO_REVIEW)
            undo = ReviewUndo(task.uid, task.title, task.notes.review)
            saveNotes(taskUid, task.notes.copy(review = ""))
        }
        return when (result) {
            is Result.Fail -> result
            is Result.Ok -> Result.Ok(Reviewed(result.data, checkNotNull(undo)))
        }
    }

    override suspend fun undoReview(undo: ReviewUndo): Result<PlanView> = session.changing {
        val task = requireTask(undo.taskUid)
        if (task.notes.review.isNotBlank()) refuse(ErrorCode.VALIDATION_ERROR, NEW_REVIEW)
        saveNotes(task.uid, task.notes.copy(review = undo.note))
    }

    private fun PlanningWriter.requireMarker(markerUid: String) {
        if (BoardRules.markers(rows()).none { it.uid == markerUid }) refuse(ErrorCode.VALIDATION_ERROR, NO_MARKER)
    }

    private fun PlanningWriter.requireTask(taskUid: String): TaskRow =
        BoardRules.task(rows(), taskUid) ?: refuse(ErrorCode.VALIDATION_ERROR, NO_TASK)
}
