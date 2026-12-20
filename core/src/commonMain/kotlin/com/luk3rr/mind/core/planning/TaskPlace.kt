/*
 * Filename: planning/TaskPlace.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

/** Where a task goes in a lane. */
sealed interface TaskPlace {
    data object Start : TaskPlace

    data object End : TaskPlace

    /** Right after another task of the lane. */
    data class After(val taskUid: String) : TaskPlace

    /** Right before another task of the lane. */
    data class Before(val taskUid: String) : TaskPlace
}

/** The planning after tasks were added, and the identifiers of the new tasks in the order they were given. */
data class TasksAdded(val plan: PlanView, val uids: List<String>)

/** The planning after something archived came back as a copy, and the identifier of the copy. */
data class Restored(val plan: PlanView, val uid: String)

/** The most tasks one call may add. */
const val MAX_TASKS_AT_ONCE = 50

/** The positions of tasks in a lane, written as ranks. */
internal object TaskRanks {
    /**
     * The ranks of [count] tasks that go to [place] among [others], the tasks of the lane in order (without the ones
     * being placed) and with every rank different. `null` when the place points to a task that is not there.
     */
    fun slots(others: List<TaskRow>, place: TaskPlace, count: Int): List<String>? {
        val (low, high) = bounds(others, place) ?: return null
        var previous = low
        return List(count) { Ranks.between(previous, high).also { previous = it } }
    }

    private fun bounds(others: List<TaskRow>, place: TaskPlace): Pair<String?, String?>? {
        val at = place.anchorUid?.let { anchor -> others.indexOfFirst { it.uid == anchor } }
        return when {
            place is TaskPlace.Start -> null to others.firstOrNull()?.rank
            place is TaskPlace.End -> others.lastOrNull()?.rank to null
            at == null || at < 0 -> null
            place is TaskPlace.After -> others[at].rank to others.getOrNull(at + 1)?.rank
            else -> others.getOrNull(at - 1)?.rank to others[at].rank
        }
    }
}

/** The task a place is next to; `null` for the start and the end. */
internal val TaskPlace.anchorUid: String?
    get() = when (this) {
        is TaskPlace.After -> taskUid
        is TaskPlace.Before -> taskUid
        else -> null
    }
