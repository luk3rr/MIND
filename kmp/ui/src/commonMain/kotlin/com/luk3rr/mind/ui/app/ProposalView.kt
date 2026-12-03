/*
 * Filename: ProposalView.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.assist.ProposedField
import com.luk3rr.mind.core.text.DiffKind
import com.luk3rr.mind.core.text.DiffSegment
import com.luk3rr.mind.core.text.wordDiff
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton

private const val CHANGED_BACKGROUND = 0.18f
private const val CENT = 0.01

/** One side of the comparison: the text without the pieces of the other side, with its own changes marked. */
private fun side(segments: List<DiffSegment>, hidden: DiffKind, mark: SpanStyle): AnnotatedString =
    buildAnnotatedString {
        segments.filter { it.kind != hidden }.forEach {
            if (it.kind == DiffKind.SAME) append(it.text) else withStyle(mark) { append(it.text) }
        }
    }

private fun marked(color: Color, decoration: TextDecoration) = SpanStyle(
    color = color,
    background = color.copy(alpha = CHANGED_BACKGROUND),
    textDecoration = decoration,
    fontWeight = FontWeight.Bold,
)

/**
 * What the person wrote beside what the model proposes, field by field, with the changed words marked. It changes
 * nothing by itself: the person takes a field, takes all or throws it away. [tag] starts the test tags.
 */
@Composable
internal fun ProposalView(
    fields: List<ProposedField>,
    cost: Double?,
    tag: String,
    onAccept: (String) -> Unit,
    onAcceptAll: () -> Unit,
    onDiscard: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.testTag("$tag-proposal").semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp)) {
        Text("Proposta do modelo", style = MaterialTheme.typography.titleSmall)
        if (fields.isEmpty()) Text("O modelo não propôs nenhuma mudança.")
        fields.forEach { field ->
            val segments = wordDiff(field.before, field.after)
            Text(field.label, style = MaterialTheme.typography.labelLarge)
            Text("Antes", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(side(segments, DiffKind.ADDED, marked(colors.error, TextDecoration.LineThrough)))
            Text("Proposta", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(side(segments, DiffKind.REMOVED, marked(colors.primary, TextDecoration.Underline)))
            TextButton(
                { onAccept(field.key) },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("$tag-use-field-${field.key}"),
            ) { Text("Usar este campo") }
        }
        cost?.let { Text("Custo da consulta: " + if (it < CENT / 2) "menos de US$ 0,01" else dollars(it)) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (fields.isNotEmpty()) {
            Button(onAcceptAll, Modifier.heightIn(min = TOUCH_TARGET).testTag("$tag-use")) { Text("Usar tudo") }
        }
        OutlinedButton(onDiscard, Modifier.heightIn(min = TOUCH_TARGET).testTag("$tag-discard")) { Text("Descartar") }
    }
}
