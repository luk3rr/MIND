/*
 * Filename: BoardApi.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.Restored
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.planning.TaskLabels
import com.luk3rr.mind.core.planning.TaskPlace
import com.luk3rr.mind.core.planning.TasksAdded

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

    /**
     * Adds tasks all or none, in the order given, at [place] of their lane (all in the lane of the task the place
     * points to, when it points to one). At most `MAX_TASKS_AT_ONCE`.
     */
    suspend fun addTasks(drafts: List<TaskDraft>, place: TaskPlace = TaskPlace.End): Result<TasksAdded> = unavailable()

    /** Puts a task at [place] of [laneUid], or of its own lane when that is `null`. */
    suspend fun placeTask(taskUid: String, laneUid: String?, place: TaskPlace): Result<PlanView> = unavailable()

    /**
     * Takes a task to [laneUid] of another subject, at [place]; it keeps its uid and gets a number of that board, and
     * the old id still finds it. Its subtasks go along; a subtask taken alone stops being one.
     */
    suspend fun moveTaskToBoard(taskUid: String, laneUid: String, place: TaskPlace): Result<PlanView> = unavailable()

    /** Sets the tags and markers of several tasks, all or none; what is `null` in a change stays as it is. */
    suspend fun labelTasks(changes: List<TaskLabels>): Result<PlanView> = unavailable()

    /** Archives several tasks and their subtasks, all or none. */
    suspend fun archiveTasks(taskUids: List<String>): Result<PlanView> = unavailable()

    /** Gives the lanes listed, of one board, the order given, in the places they held. */
    suspend fun reorderLanes(laneUids: List<String>): Result<PlanView> = unavailable()

    /**
     * Gives the tasks of a lane the order of [taskUids]: they take, in that order, the places the same tasks had, and
     * the other tasks of the lane stay where they are.
     */
    suspend fun reorderTasks(laneUid: String, taskUids: List<String>): Result<PlanView> = unavailable()

    /** Deletes a task and its subtasks (as the planning deletes: the rows stay, marked). */
    suspend fun archiveTask(taskUid: String): Result<PlanView> = unavailable()

    /**
     * Brings an archived task back as a new one at the end of its lane, with its markers, tags and archived subtasks.
     * It is a copy because a deletion wins over any change when devices exchange their data.
     */
    suspend fun restoreTask(taskUid: String): Result<Restored> = unavailable()
}
