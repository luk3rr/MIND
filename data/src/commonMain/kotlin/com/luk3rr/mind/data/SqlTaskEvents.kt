/*
 * Filename: SqlTaskEvents.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.planning.ChangeOrigin
import com.luk3rr.mind.core.planning.EditedField
import com.luk3rr.mind.core.planning.LaneSpot
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.TaskEvent
import com.luk3rr.mind.core.planning.TaskEventKind

private val LANE_SPOT_COLUMNS = listOf("subject_uid", "lane_uid", "lane", "state")

private val EVENT_COLUMNS = listOf("uid", "task_uid", "at", "kind", "origin", "client", "fields", "previous_uid") +
    LANE_SPOT_COLUMNS.map { "from_$it" } + LANE_SPOT_COLUMNS.map { "to_$it" }

private fun Columns.spot(): LaneSpot? {
    val subject = text()
    val lane = text()
    val title = text()
    val state = text()
    return if (subject == null || lane == null) {
        null
    } else {
        LaneSpot(subject, lane, title.orEmpty(), LaneState.valueOf(checkNotNull(state).uppercase()))
    }
}

/** The history of the cards, oldest first. */
internal fun SqlDriver.eventRows(): List<TaskEvent> = rows(
    "SELECT ${EVENT_COLUMNS.joinToString()} FROM task_event WHERE deleted_at IS NULL ORDER BY at, uid",
) {
    with(Columns(it)) {
        TaskEvent(
            uid = checkNotNull(text()),
            taskUid = checkNotNull(text()),
            at = checkNotNull(text()),
            kind = TaskEventKind.valueOf(checkNotNull(text()).uppercase()),
            origin = ChangeOrigin.valueOf(checkNotNull(text()).uppercase()),
            client = text(),
            fields = checkNotNull(text()).split(',').filter { name -> name.isNotEmpty() }
                .map { name -> EditedField.valueOf(name.uppercase()) }.toSet(),
            previousUid = text(),
        ).copy(from = spot(), to = spot())
    }
}

private fun LaneSpot?.values(): List<String?> =
    listOf(this?.subjectUid, this?.laneUid, this?.lane, this?.state?.name?.lowercase())

/** Adds one entry to the history; nothing there is ever changed. */
internal fun SqlDriver.insertEvent(event: TaskEvent) {
    val values = listOf(
        event.uid,
        event.taskUid,
        event.at,
        event.kind.name.lowercase(),
        event.origin.name.lowercase(),
        event.client,
        event.fields.sorted().joinToString(",") { it.name.lowercase() },
        event.previousUid,
    ) + event.from.values() + event.to.values()
    run("INSERT INTO task_event (${EVENT_COLUMNS.joinToString()}) VALUES (${values.joinToString { "?" }})", values)
}
