/*
 * Filename: QuestionCard.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.Feedback
import com.luk3rr.mind.core.contract.QuestionView
import com.luk3rr.mind.ui.CardMarkdown
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.theme.RatingColors

/** The smallest height of a thing the finger or the pen can hit (44 dp). */
val CONFIDENCE_LABELS = listOf("Chute", "Acho que sim", "Certeza")

/** The statement and the options of a question; the one chosen is marked, and nothing is revealed. */
@Composable
fun QuestionBody(view: QuestionView, chosen: String?, enabled: Boolean, onChoose: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardMarkdown(view.statement)
        Pictures(view.images, "statement")
        view.options.forEach { option ->
            val selected = option.key == chosen
            val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            Row(
                Modifier.fillMaxWidth().heightIn(min = TOUCH_TARGET)
                    .border(if (selected) 2.dp else 1.dp, color, RoundedCornerShape(12.dp))
                    .selectable(selected, enabled = enabled, role = Role.RadioButton) { onChoose(option.key) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("option-${option.key}"),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(option.key, style = MaterialTheme.typography.titleMedium)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardMarkdown(option.text)
                    Pictures(view.images, "option.${option.key}")
                }
            }
        }
    }
}

/** How sure the student is before answering: three buttons, with their number on the keyboard of a desktop. */
@Composable
fun ConfidencePicker(chosen: Int?, enabled: Boolean, keyboardHints: Boolean, onChoose: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Confiança", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CONFIDENCE_LABELS.forEachIndexed { index, label ->
                val level = index + 1
                OutlinedButton(
                    onClick = { onChoose(level) },
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = TOUCH_TARGET).testTag("confidence-$level"),
                    border = androidx.compose.foundation.BorderStroke(
                        if (chosen == level) 2.dp else 1.dp,
                        if (chosen == level) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                ) { Text(withKey(label, level.toString(), keyboardHints)) }
            }
        }
    }
}

/** The correction of one answer: whether it was right, the key, the comment of each option and where it came from. */
@Composable
fun FeedbackCard(feedback: Feedback, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardMarkdown(feedback.statement)
            Pictures(feedback.images, "statement")
            Text(
                if (feedback.correct) "Resposta correta!" else "Resposta errada.",
                color = if (feedback.correct) RatingColors.good else RatingColors.again,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.testTag("verdict"),
            )
            feedback.options.forEach { option ->
                val mark =
                    when (option.key) {
                        feedback.correctKey -> "✓"
                        feedback.answer -> "✗"
                        else -> " "
                    }
                Text("$mark ${option.key}) ${option.text}", style = MaterialTheme.typography.bodyMedium)
                Pictures(feedback.images, "option.${option.key}")
                if (option.why.isNotBlank()) {
                    Text(
                        option.why,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp),
                    )
                }
            }
            if (feedback.explanation.isNotBlank()) {
                HorizontalDivider()
                CardMarkdown(feedback.explanation)
                Pictures(feedback.images, "explanation")
            }
            if (feedback.sourceTitle.isNotBlank()) {
                Text(
                    "Fonte: ${feedback.sourceTitle}" + (feedback.sourcePage?.let { ", p. $it" } ?: ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SeeInPdf(pdfTarget(feedback.pdfSource), "see-pdf-feedback")
        }
    }
}

/** A list of corrections, one card each. */
@Composable
fun FeedbackList(entries: List<Feedback>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { entries.forEach { FeedbackCard(it) } }
}
