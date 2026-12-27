/*
 * Filename: DescriptionField.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Segmented
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private const val DESCRIPTION_LINES = 5
private const val MIN_HEIGHT = 96f
private const val MAX_HEIGHT = 2000f
private val EXPANDED_HEIGHT = 360.dp
private val MODES = listOf("Renderizado", "Texto")
private val MODE_TAGS = listOf("task-description-mode-rendered", "task-description-mode-raw")
private const val RENDERED = 0
private const val RAW = 1

/**
 * The description of a task, written in Markdown: read as it looks or edited as it is kept. It opens rendered, and as
 * text when there is nothing yet. It follows its text until the handle under it is dragged, which sets its height.
 */
@Composable
internal fun DescriptionField(model: PlanningModel, editor: TaskEditor) {
    val revision = LocalDataRevision.current
    LaunchedEffect(model, editor, revision) { model.mentions.refresh() }
    var mode by remember(editor) { mutableStateOf(if (editor.description.isBlank()) RAW else RENDERED) }
    var shown by remember { mutableFloatStateOf(MIN_HEIGHT) }
    val density = LocalDensity.current
    val dragged = editor.descriptionHeight
    val size = when {
        dragged != null -> Modifier.height(dragged.dp)
        editor.expanded -> Modifier.heightIn(min = EXPANDED_HEIGHT)
        else -> Modifier
    }
    val box = Modifier.fillMaxWidth().then(size).onSizeChanged { shown = with(density) { it.height.toDp().value } }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Descrição", style = MaterialTheme.typography.bodySmall)
            Segmented(MODES, mode, { mode = it }, { MODE_TAGS[it] })
        }
        if (mode == RAW) {
            MentionField(
                model,
                editor,
                box.testTag("task-description"),
                minLines = DESCRIPTION_LINES,
                tall = dragged != null || editor.expanded,
            )
        } else {
            Rendered(model.mentions, editor, box, scrolls = dragged != null)
        }
        ResizeHandle { delta ->
            val from = editor.descriptionHeight ?: shown
            editor.descriptionHeight = (from + with(density) { delta.toDp().value }).coerceIn(MIN_HEIGHT, MAX_HEIGHT)
        }
    }
}

/** The grip under a box that is dragged to make it taller or shorter. */
@Composable
private fun ResizeHandle(onDrag: (Float) -> Unit) {
    val drag = rememberDraggableState(onDrag)
    Box(
        Modifier.fillMaxWidth().height(TOUCH_TARGET / 2).draggable(drag, Orientation.Vertical)
            .testTag("task-description-resize").semantics { contentDescription = "Arrastar para mudar a altura" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width = Space.xl * 2, height = Space.xs).background(LocalPalette.current.line, CircleShape))
    }
}

@Composable
private fun Rendered(mentions: MentionsModel, editor: TaskEditor, size: Modifier, scrolls: Boolean) {
    val palette = LocalPalette.current
    val scroll = if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Box(
        size.border(1.dp, palette.line, RoundedCornerShape(Corners.control)).heightIn(min = Space.xl * 2)
            .then(scroll).padding(Space.s).testTag("task-description-rendered"),
    ) {
        if (editor.description.isBlank()) {
            Text("Sem descrição.", color = palette.muted)
        } else {
            MentionMarkdown(mentions, editor.description) { editor.description = it }
        }
    }
}
