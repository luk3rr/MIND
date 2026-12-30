/*
 * Filename: planning/BoardRules.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.listing.NaturalOrder

private val LANE_ORDER = compareBy<LaneRow>({ it.rank }, { it.uid })
private val TASK_ORDER = compareBy<TaskRow>({ it.rank }, { it.uid })
private val MARKER_ORDER = compareBy<MarkerRow>({ it.rank }, { it.uid })

/** The rules of the boards, read from the stored rows. */
internal object BoardRules {
    /**
     * The lanes of a subject, in order. A subject always shows at least one: two devices may each have deleted a
     * different lane of the last two, and then the first one stays.
     */
    fun lanes(rows: PlanRows, subjectUid: String): List<LaneRow> {
        val all = rows.lanes.filter { it.subjectUid == subjectUid }.sortedWith(LANE_ORDER)
        return all.filter { !it.deleted }.ifEmpty { all.take(1) }
    }

    fun markers(rows: PlanRows): List<MarkerRow> = rows.markers.filter { !it.deleted }.sortedWith(MARKER_ORDER)

    /**
     * The board of a subject. A task whose lane is gone appears in the first one. [today] is the study day, against
     * which a due date is overdue.
     */
    fun board(rows: PlanRows, subjectUid: String, today: String = ""): List<LaneView> {
        val lanes = lanes(rows, subjectUid)
        val first = lanes.firstOrNull() ?: return emptyList()
        val shown = lanes.associateBy { it.uid }
        val tasks = rows.tasks.filter { !it.deleted && it.subjectUid == subjectUid }.sortedWith(TASK_ORDER)
        val laneOf = tasks.associate { it.uid to (shown[it.laneUid] ?: first) }
        val parents = parents(tasks)
        val children = parents.entries.groupBy({ it.value.uid }, { it.key })
        val marked = markedTasks(rows)
        val tagged = rows.tags.filter { !it.deleted }.groupBy { it.taskUid }
        val prefixes = rows.subjects.filter { !it.deleted }.associate { it.uid to it.prefix }
        fun idOf(task: TaskRow) = CardIds.format(prefixes[task.subjectUid], task.number)
        val views = tasks.map { task ->
            val lane = laneOf.getValue(task.uid)
            val own = children[task.uid].orEmpty()
            TaskView(
                uid = task.uid,
                subjectUid = subjectUid,
                laneUid = lane.uid,
                title = task.title,
                markers = marked[task.uid].orEmpty(),
                description = task.notes.description,
                tags = tagged[task.uid].orEmpty().map { it.title }.sortedWith(NaturalOrder),
                due = task.notes.dueDate?.let { DueView(it, it < today && lane.state != LaneState.DONE, it < today) },
                parent = parents[task.uid]?.let { TaskRef(it.uid, it.title, idOf(it)) },
                children = own.size,
                childrenDone = own.count { laneOf.getValue(it).state == LaneState.DONE },
                number = task.number,
                id = idOf(task),
                formerIds = task.former.mapNotNull { CardIds.format(prefixes[it.subjectUid], it.number) },
                createdAt = task.createdAt,
            )
        }.groupBy { it.laneUid }
        return lanes.map { LaneView(it.uid, it.title, it.state, views[it.uid].orEmpty()) }
    }

    /**
     * The parent of each task that has one. There is one level: a task whose parent points to a task of the subject
     * has none, which is also what two devices that made each the parent of the other see.
     */
    private fun parents(tasks: List<TaskRow>): Map<String, TaskRow> {
        val byUid = tasks.associateBy { it.uid }
        fun pointedBy(task: TaskRow) = task.notes.parentUid?.takeIf { it != task.uid }?.let(byUid::get)
        return tasks.mapNotNull { task ->
            pointedBy(task)?.takeIf { pointedBy(it) == null }?.let { task.uid to it }
        }.toMap()
    }

    private fun markedTasks(rows: PlanRows): Map<String, Set<String>> {
        val there = markers(rows).map { it.uid }.toSet()
        return rows.marks.filter { !it.deleted && it.markerUid in there }
            .groupBy({ it.taskUid }, { it.markerUid }).mapValues { it.value.toSet() }
    }

    /** The task, while it and its subject are there. */
    fun task(rows: PlanRows, taskUid: String): TaskRow? {
        val task = rows.tasks.firstOrNull { it.uid == taskUid && !it.deleted } ?: return null
        return task.takeIf { rows.subjects.any { subject -> subject.uid == it.subjectUid && !subject.deleted } }
    }

    /** The lane, while it is shown on the board of a subject that is there. */
    fun lane(rows: PlanRows, laneUid: String): LaneRow? {
        val lane = rows.lanes.firstOrNull { it.uid == laneUid } ?: return null
        if (rows.subjects.none { it.uid == lane.subjectUid && !it.deleted }) return null
        return lanes(rows, lane.subjectUid).firstOrNull { it.uid == laneUid }
    }

    /** The rank that puts a task at the end of a lane. */
    fun lastTaskRank(rows: PlanRows, laneUid: String): String =
        Ranks.between(rows.tasks.filter { it.laneUid == laneUid }.maxOfOrNull { it.rank }, null)

    /** The rank that puts a lane at the end of the board of a subject. */
    fun lastLaneRank(rows: PlanRows, subjectUid: String): String =
        Ranks.between(rows.lanes.filter { it.subjectUid == subjectUid }.maxOfOrNull { it.rank }, null)

    /** The rank that puts a marker at the end of the list. */
    fun lastMarkerRank(rows: PlanRows): String = Ranks.between(rows.markers.maxOfOrNull { it.rank }, null)

    /** The ranks that move a lane one place; empty when it cannot move that way. */
    fun movedLane(rows: PlanRows, lane: LaneRow, up: Boolean): Map<String, String> =
        Ranks.moved(lanes(rows, lane.subjectUid).map { it.uid to it.rank }, lane.uid, up)
}

/** The tasks of a lane in their order, with the ones whose lane is [laneUid] only. */
internal fun PlanRows.laneTasks(laneUid: String): List<TaskRow> =
    tasks.filter { !it.deleted && it.laneUid == laneUid }.sortedWith(TASK_ORDER)
