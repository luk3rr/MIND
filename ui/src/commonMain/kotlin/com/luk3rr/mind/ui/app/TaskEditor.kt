/*
 * Filename: TaskEditor.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.planning.TaskView

/** The task being written in its dialog; [taskUid] is `null` for a new one. */
class TaskEditor(val taskUid: String?, subjectUid: String, laneUid: String, task: TaskView? = null) {
    var subjectUid by mutableStateOf(subjectUid)
        private set
    var laneUid by mutableStateOf(laneUid)
    var title by mutableStateOf(task?.title.orEmpty())
    var markers by mutableStateOf(task?.markers.orEmpty())
    var description by mutableStateOf(task?.description.orEmpty())
    var tags by mutableStateOf(task?.tags.orEmpty())
    var newTag by mutableStateOf("")
    var due by mutableStateOf(task?.due?.date.orEmpty())
    var parentUid by mutableStateOf(task?.parent?.uid)

    /** Whether the dialog takes the whole window. */
    var expanded by mutableStateOf(false)

    /** The height the description was dragged to, in dp; `null` while it follows its text. */
    var descriptionHeight by mutableStateOf<Float?>(null)

    /** Whether the deletion of the task waits to be confirmed. */
    var deleting by mutableStateOf(false)

    /** Takes the task to a lane of another subject, where the parent it had is not. */
    fun moveTo(subjectUid: String, laneUid: String) {
        this.subjectUid = subjectUid
        this.laneUid = laneUid
        parentUid = null
    }

    fun check(markerUid: String, checked: Boolean) {
        markers = if (checked) markers + markerUid else markers - markerUid
    }

    /** Puts a tag on the task, once: the same tag in another case is the one it has. */
    fun addTag(tag: String) {
        val text = tag.trim()
        if (text.isNotEmpty() && tags.none { it.equals(text, ignoreCase = true) }) tags = tags + text
        newTag = ""
    }

    fun removeTag(tag: String) {
        tags = tags - tag
    }

    /** What is saved; a tag typed and not yet added goes too. */
    fun draft() = TaskDraft(
        subjectUid,
        laneUid,
        title,
        markers,
        description,
        if (newTag.isBlank() || tags.any { it.equals(newTag.trim(), ignoreCase = true) }) tags else tags + newTag,
        due,
        parentUid,
    )
}
