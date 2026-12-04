/*
 * Filename: ProposalView.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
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
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private const val CHANGED_BACKGROUND = 0.18f
private const val CENT = 0.01
private val STRIPE_WIDTH = 3.dp

/** One side of the comparison: the text without the pieces of the other side, with its own changes marked. */
private fun side(segments: List<DiffSegment>, hidden: DiffKind, decoration: TextDecoration, color: Color) =
    buildAnnotatedString {
        val mark = SpanStyle(
            color = color,
            background = color.copy(alpha = CHANGED_BACKGROUND),
            textDecoration = decoration,
            fontWeight = FontWeight.Bold,
        )
        segments.filter { it.kind != hidden }.forEach {
            if (it.kind == DiffKind.SAME) append(it.text) else withStyle(mark) { append(it.text) }
        }
    }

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
    Column(Modifier.testTag("$tag-proposal").semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = LocalPalette.current.line)
        Text("Proposta do modelo", style = MaterialTheme.typography.titleMedium)
        if (fields.isEmpty()) Text("O modelo não propôs nenhuma mudança.")
        fields.forEach { FieldChange(it, tag, onAccept) }
        cost?.let { Text("Custo da consulta: " + if (it < CENT / 2) "menos de US$ 0,01" else dollars(it)) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (fields.isNotEmpty()) {
            Button(onAcceptAll, Modifier.heightIn(min = TOUCH_TARGET).testTag("$tag-use")) { Text("Usar tudo") }
        }
        OutlinedButton(onDiscard, Modifier.heightIn(min = TOUCH_TARGET).testTag("$tag-discard")) { Text("Descartar") }
    }
}

/** One field the model would change: its name, how it is and how it would be, each in a block of its own. */
@Composable
private fun FieldChange(field: ProposedField, tag: String, onAccept: (String) -> Unit) {
    val palette = LocalPalette.current
    val segments = wordDiff(field.before, field.after)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(field.label, style = MaterialTheme.typography.titleSmall)
            Version("Antes", palette.danger, side(segments, DiffKind.ADDED, TextDecoration.LineThrough, palette.danger))
            Version(
                "Proposta",
                palette.success,
                side(segments, DiffKind.REMOVED, TextDecoration.Underline, palette.success),
            )
            OutlinedButton({ onAccept(field.key) }, Modifier.testTag("$tag-use-field-${field.key}")) {
                Text("Usar este campo")
            }
        }
    }
}

/** One of the two texts of a comparison, under its name and with a stripe of its color at the left. */
@Composable
private fun Version(name: String, color: Color, text: AnnotatedString) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.control))
            .background(LocalPalette.current.background)
            .drawBehind { drawRect(color, size = Size(STRIPE_WIDTH.toPx(), size.height)) }
            .padding(start = Space.m, end = Space.s, top = Space.s, bottom = Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Pill(name, color)
        Text(text)
    }
}
