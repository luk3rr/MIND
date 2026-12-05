/*
 * Filename: DetailApi.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.ReviewUndo
import com.luk3rr.mind.core.planning.Reviewed

/** The markers of what was done and the reviews of tasks. Every change answers the planning after it. */
interface DetailApi {
    /** Adds a marker at the end of the list, for the whole planning. */
    suspend fun addMarker(title: String): Result<PlanView> = unavailable()

    suspend fun renameMarker(markerUid: String, title: String): Result<PlanView> = unavailable()

    /** Moves a marker one place towards the start ([up]) or the end of the list. */
    suspend fun moveMarker(markerUid: String, up: Boolean): Result<PlanView> = unavailable()

    /** Deletes a marker, which leaves every task. */
    suspend fun deleteMarker(markerUid: String): Result<PlanView> = unavailable()

    /** Marks the review of a task as done: what was to review is cleared. */
    suspend fun markReviewed(taskUid: String): Result<Reviewed> = unavailable()

    suspend fun undoReview(undo: ReviewUndo): Result<PlanView> = unavailable()
}
