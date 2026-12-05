/*
 * Filename: planning/BoardRules.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

private val LANE_ORDER = compareBy<LaneRow>({ it.rank }, { it.uid })
private val TASK_ORDER = compareBy<TaskRow>({ it.rank }, { it.uid })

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

    /** The board of a subject. A task whose lane is gone appears in the first one. */
    fun board(rows: PlanRows, subjectUid: String): List<LaneView> {
        val lanes = lanes(rows, subjectUid)
        val first = lanes.firstOrNull() ?: return emptyList()
        val shown = lanes.map { it.uid }.toSet()
        val tasks = rows.tasks.filter { !it.deleted && it.subjectUid == subjectUid }.sortedWith(TASK_ORDER)
            .map { TaskView(it.uid, subjectUid, if (it.laneUid in shown) it.laneUid else first.uid, it.title) }
            .groupBy { it.laneUid }
        return lanes.map { LaneView(it.uid, it.title, it.state, tasks[it.uid].orEmpty()) }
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

    /** The ranks that move a lane one place; empty when it cannot move that way. */
    fun movedLane(rows: PlanRows, lane: LaneRow, up: Boolean): Map<String, String> =
        Ranks.moved(lanes(rows, lane.subjectUid).map { it.uid to it.rank }, lane.uid, up)
}
