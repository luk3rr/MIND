/*
 * Filename: McpPlanFind.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.core.planning.TaskView

/**
 * The one task a call names by [PlanTaskFind.taskUid] or by [PlanTaskFind.id]; a subject, when given, must be its own,
 * and is what says which board a bare number is from.
 */
internal fun PlanView.findOne(wanted: PlanTaskFind): Result<TaskView> {
    val name = listOfNotNull(wanted.taskUid, wanted.id).singleOrNull()?.trim()
        ?: return invalid("Say the task with either taskUid or id.")
    val named = wanted.subjectUid != null || wanted.subject != null
    val boards = subjectsNamed(wanted.subjectUid, wanted.subject)
    if (named && boards.isEmpty()) return noSubject()
    val number = name.toIntOrNull()
    if (number != null && !named) return invalid("id: give the subject too, or the whole id, such as PORT-$number.")
    val matches = if (number != null) numbered(boards, number) else called(boards, name)
    return when (matches.size) {
        1 -> Result.Ok(matches.single())

        0 -> if (named) invalid("There is no task '$name' in that subject.") else noTask()

        else -> invalid(
            "'$name' names more than one task; use taskUid: " +
                matches.joinToString { "${it.uid} (${it.id}, ${it.title})" } + ".",
        )
    }
}

private fun numbered(boards: List<SubjectView>, number: Int): List<TaskView> =
    boards.flatMap { it.tasks }.filter { it.id?.substringAfterLast('-')?.toIntOrNull() == number }

/** By uid, then by the id shown now, then by one the card had before. */
private fun PlanView.called(boards: List<SubjectView>, name: String): List<TaskView> {
    val tasks = boards.flatMap { it.tasks }
    val id = name.uppercase()
    return tasks.filter { it.uid == name }
        .ifEmpty { tasks.filter { it.id == id } }
        .ifEmpty { tasks.filter { it.uid == uidOf(name) } }
}
