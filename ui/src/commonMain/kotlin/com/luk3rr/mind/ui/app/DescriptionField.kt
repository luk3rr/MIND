/*
 * Filename: DescriptionField.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.CardMarkdown
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.Segmented
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private const val DESCRIPTION_LINES = 5
private val MODES = listOf("Renderizado", "Raw")
private val MODE_TAGS = listOf("task-description-mode-rendered", "task-description-mode-raw")
private const val RENDERED = 0
private const val RAW = 1

/**
 * The description of a task, written in Markdown: read as it looks or edited as it is kept. It opens rendered, and as
 * text when there is nothing yet; [owner] is what is being written, so another one starts over.
 */
@Composable
internal fun DescriptionField(owner: Any, text: String, onChange: (String) -> Unit) {
    var mode by remember(owner) { mutableStateOf(if (text.isBlank()) RAW else RENDERED) }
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
            OutlinedTextField(
                text,
                onChange,
                Modifier.fillMaxWidth().testTag("task-description"),
                minLines = DESCRIPTION_LINES,
            )
        } else {
            Rendered(text)
        }
    }
}

@Composable
private fun Rendered(text: String) {
    val palette = LocalPalette.current
    val frame = Modifier.fillMaxWidth().border(1.dp, palette.line, RoundedCornerShape(Corners.control))
    Box(
        frame.heightIn(min = Space.xl * 2).padding(Space.s).testTag("task-description-rendered"),
    ) {
        if (text.isBlank()) {
            Text("Sem descrição.", color = palette.muted)
        } else {
            CardMarkdown(text, keepLineBreaks = true)
        }
    }
}
