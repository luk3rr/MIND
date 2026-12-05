/*
 * Filename: BoardApi.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.TaskDraft

/** The board of a subject: its lanes and tasks. Every change answers the planning after it. */
@Suppress("TooManyFunctions") // one function per thing the person can do with a board
interface BoardApi {
    /** Adds a lane at the end of the board. */
    suspend fun addLane(subjectUid: String, title: String, state: LaneState): Result<PlanView> = unavailable()

    suspend fun renameLane(laneUid: String, title: String): Result<PlanView> = unavailable()

    suspend fun setLaneState(laneUid: String, state: LaneState): Result<PlanView> = unavailable()

    /** Moves a lane one place towards the start ([up]) or the end of the board. */
    suspend fun moveLane(laneUid: String, up: Boolean): Result<PlanView> = unavailable()

    /** Deletes a lane, sending its tasks to [destinationUid]; the last lane stays. */
    suspend fun deleteLane(laneUid: String, destinationUid: String?): Result<PlanView> = unavailable()

    /** Adds a task at the end of its lane. */
    suspend fun createTask(draft: TaskDraft): Result<PlanView> = unavailable()

    suspend fun editTask(taskUid: String, draft: TaskDraft): Result<PlanView> = unavailable()

    /** Moves a task to the end of another lane of its subject. */
    suspend fun moveTask(taskUid: String, laneUid: String): Result<PlanView> = unavailable()

    suspend fun deleteTask(taskUid: String): Result<PlanView> = unavailable()
}
