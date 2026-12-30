/*
 * Filename: planning/PlanFilters.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.listing.NaturalOrder
import com.luk3rr.mind.core.listing.plain

/** Which due dates are wanted. */
enum class DueFilter { OVERDUE, UPCOMING, NONE }

/** What the person wants to see of the tasks; every part that is set must hold. */
data class PlanFilter(
    val subjectUid: String? = null,
    /** The name of a lane, which several subjects may have. */
    val lane: String? = null,
    val tag: String? = null,
    val due: DueFilter? = null,
    val parentUid: String? = null,
    /** A collection of workspaces: only the subjects that lead to a workspace in it. */
    val collectionUid: String? = null,
    /** A category of task, which the code calls a marker. */
    val markerUid: String? = null,
)

/** A task with where it is. */
data class PlacedTask(val subject: SubjectView, val lane: LaneView, val task: TaskView)

/** What there is to filter by. */
data class FilterOptions(val lanes: List<String>, val tags: List<String>, val parents: List<TaskView>)

/** How far the tasks of a subject are: by the state of the lane each one is in. */
data class Progress(val done: Int, val doing: Int, val total: Int)

val SubjectView.progress: Progress
    get() {
        fun count(state: LaneState) = lanes.filter { it.state == state }.sumOf { it.tasks.size }
        return Progress(count(LaneState.DONE), count(LaneState.DOING), tasks.size)
    }

/** Every task of every subject, in the order of the queue and of the boards. */
fun PlanView.placedTasks(): List<PlacedTask> = subjects.flatMap { subject ->
    subject.lanes.flatMap { lane -> lane.tasks.map { PlacedTask(subject, lane, it) } }
}

/** What there is to filter by: in every subject, or only in the one whose board is open. */
fun PlanView.filterOptions(board: SubjectView? = null): FilterOptions {
    val among = board?.let(::listOf) ?: subjects
    val tasks = among.flatMap { it.tasks }
    return FilterOptions(
        among.flatMap { it.lanes }.map { it.title }.distinctBy { it.lowercase() },
        tasks.flatMap { it.tags }.distinctBy { it.lowercase() }.sortedWith(NaturalOrder),
        tasks.filter { it.children > 0 },
    )
}

/** The filter without what is no longer there to choose, such as a tag taken from its last task. */
fun PlanFilter.within(plan: PlanView): PlanFilter {
    val options = plan.filterOptions()
    return copy(
        subjectUid = subjectUid?.takeIf { plan.subject(it) != null },
        lane = lane?.takeIf { wanted -> options.lanes.any { it.equals(wanted, ignoreCase = true) } },
        tag = tag?.takeIf { wanted -> options.tags.any { it.equals(wanted, ignoreCase = true) } },
        parentUid = parentUid?.takeIf { wanted -> options.parents.any { it.uid == wanted } },
        collectionUid = collectionUid?.takeIf { wanted -> plan.collections.any { it.uid == wanted } },
        markerUid = markerUid?.takeIf { wanted -> plan.markers.any { it.uid == wanted } },
    )
}

/** The filter without what says where a task is, which the board of one subject already does. */
fun PlanFilter.onBoard(): PlanFilter = copy(subjectUid = null, collectionUid = null, lane = null)

/** The lanes of the board of a subject, each with only the tasks the filters and the search leave. */
fun SubjectView.foundLanes(filter: PlanFilter, search: PlanSearch, sort: PlanSort = PlanSort.MANUAL): List<LaneView> {
    val onBoard = filter.onBoard()
    val named = !search.active || search.finds(this)
    return lanes.map { lane ->
        val found = lane.tasks.filter { onBoard.holdsTask(it) && (named || search.finds(it)) }
        lane.copy(tasks = found.inOrderOf(sort) { it })
    }
}

fun PlanFilter.matches(placed: PlacedTask): Boolean = holdsPlace(placed) && holdsTask(placed.task)

private fun PlanFilter.holdsPlace(placed: PlacedTask): Boolean {
    val subjectHolds = subjectUid == null || placed.subject.uid == subjectUid
    val collectionHolds = collectionUid == null || collectionUid in placed.subject.collectionUids
    return subjectHolds && collectionHolds && (lane == null || placed.lane.title.equals(lane, ignoreCase = true))
}

private fun PlanFilter.holdsTask(task: TaskView): Boolean {
    val tagHolds = tag == null || task.tags.any { it.equals(tag, ignoreCase = true) }
    val parentHolds = parentUid == null || task.parent?.uid == parentUid
    val markerHolds = markerUid == null || markerUid in task.markers
    return tagHolds && parentHolds && markerHolds && holdsDue(task.due)
}

private fun PlanFilter.holdsDue(date: DueView?): Boolean = when (due) {
    null -> true
    DueFilter.OVERDUE -> date?.overdue == true
    DueFilter.UPCOMING -> date != null && !date.passed
    DueFilter.NONE -> date == null
}

/** The tasks the filters and the search leave, in order; a subject found by its name keeps every one of its tasks. */
fun PlanView.foundTasks(filter: PlanFilter, search: PlanSearch, sort: PlanSort = PlanSort.MANUAL): List<PlacedTask> =
    placedTasks()
        .filter(filter::matches)
        .filter { !search.active || search.finds(it.subject) || search.finds(it.task) }
        .inOrderOf(sort) { it.task }

/**
 * What the person types to find a subject or a task, ignoring case and accents: every word has to be in the name of
 * the subject, or in the title, an identifier, a tag or a marker of the task. A word starting with `#` is a tag.
 */
class PlanSearch(typed: String, private val markers: List<MarkerView> = emptyList()) {
    private val words = plain(typed).split(' ', '[', ']').filter { it.isNotEmpty() && it != "#" }

    val active: Boolean get() = words.isNotEmpty()

    fun finds(subject: SubjectView): Boolean = plain(subject.title).let { title -> words.all { it in title } }

    fun finds(task: TaskView): Boolean {
        val marked = markers.filter { it.uid in task.markers }.map { it.title }
        val tags = task.tags.map { "#" + plain(it) }
        val text = plain((listOfNotNull(task.title, task.id) + task.formerIds + marked).joinToString(" "))
        return words.all { word ->
            if (word.startsWith('#')) tags.any { it.startsWith(word) } else word in text || tags.any { word in it }
        }
    }
}
