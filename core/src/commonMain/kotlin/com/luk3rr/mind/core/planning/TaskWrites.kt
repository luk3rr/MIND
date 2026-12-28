/*
 * Filename: planning/TaskWrites.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.PlanningWriter
import com.luk3rr.mind.core.text.trimJs

internal const val MAX_TAG = 40

private const val BAD_DUE = "Este prazo não é um dia do calendário."
private const val LONG_TAG = "Use até $MAX_TAG caracteres em uma tag."
private const val BAD_PARENT = "Esta tarefa não pode ser a pai: há um só nível."

/** The details of a draft once they were checked, as they are stored. */
internal data class CheckedTask(val notes: TaskNotes, val markers: Set<String>, val tags: Map<String, String>)

/** Checks what was typed in a draft, besides the title and the places it points to. */
internal fun checked(draft: TaskDraft): Result<CheckedTask> {
    val due = trimJs(draft.due)
    val date = due.takeIf { it.isNotEmpty() }
    if (date != null && !DueDates.isDay(date)) return invalid("due", BAD_DUE)
    val tags = draft.tags.map { trimJs(trimJs(it).trimStart('#')).uppercase() }.filter { it.isNotEmpty() }
    if (tags.any { it.length > MAX_TAG }) return invalid("tags", LONG_TAG)
    val notes = TaskNotes(trimJs(draft.description), date, draft.parentUid)
    return Result.Ok(CheckedTask(notes, draft.markers, tags.associateBy { it.lowercase() }))
}

private fun invalid(field: String, message: String) =
    fail(ErrorCode.VALIDATION_ERROR, message, listOf(FieldError(field, message)))

/** Refuses a parent that is not a task of the same subject, one level up. */
internal fun PlanningWriter.requireParent(draft: TaskDraft, taskUid: String?) {
    val parentUid = draft.parentUid ?: return
    val tasks = BoardRules.board(rows(), draft.subjectUid).flatMap { it.tasks }
    val parent = tasks.firstOrNull { it.uid == parentUid }
    val hasChildren = tasks.any { it.uid == taskUid && it.children > 0 }
    val allowed = parent != null && parent.uid != taskUid && parent.parent == null
    if (!allowed || hasChildren) refuse(ErrorCode.VALIDATION_ERROR, BAD_PARENT)
}

/** Checks and unchecks the markers of a task, writing only what changes. */
internal fun PlanningWriter.saveMarks(taskUid: String, wanted: Set<String>, at: String) {
    val rows = rows()
    val checked = rows.marks.filter { it.taskUid == taskUid && !it.deleted }.map { it.markerUid }.toSet()
    BoardRules.markers(rows).map { it.uid }.forEach { marker ->
        if ((marker in wanted) != (marker in checked)) saveMark(taskUid, marker, marker in wanted, at)
    }
}

/** Adds and removes the tags of a task ([wanted] by key), writing only what changes. */
internal fun PlanningWriter.saveTags(taskUid: String, wanted: Map<String, String>, at: String) {
    val present = rows().tags.filter { it.taskUid == taskUid && !it.deleted }.associate { it.key to it.title }
    wanted.forEach { (key, title) ->
        if (present[key] != title) saveTag(TagRow(taskUid, key, title), at)
    }
    present.filterKeys { it !in wanted }.forEach { (key, title) ->
        saveTag(TagRow(taskUid, key, title, deleted = true), at)
    }
}

/**
 * Writes a new task that is a copy of [old]: its details, markers and tags come along. [parentUid] is the parent of the
 * copy, when it has one.
 */
internal fun PlanningWriter.copyTask(
    old: TaskRow,
    uid: String,
    laneUid: String,
    rank: String,
    parentUid: String?,
    at: String,
    subjectUid: String = old.subjectUid,
) {
    val rows = rows()
    val notes = old.notes.copy(parentUid = parentUid)
    insertTask(
        old.copy(uid = uid, subjectUid = subjectUid, laneUid = laneUid, rank = rank, deleted = false, notes = notes),
        at,
    )
    rows.marks.filter { it.taskUid == old.uid && !it.deleted }.forEach { saveMark(uid, it.markerUid, true, at) }
    rows.tags.filter { it.taskUid == old.uid && !it.deleted }.forEach { saveTag(TagRow(uid, it.key, it.title), at) }
}
