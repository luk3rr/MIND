/*
 * Filename: PlanBand.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

const val PLAN_BAND_TAG: String = "plan-band"

/** How long ago the queue last moved on from a subject, in words. */
internal fun seenLabel(days: Int?): String = when (days) {
    null -> "ainda não visto"
    0 -> "visto hoje"
    1 -> "visto há 1 dia"
    else -> "visto há $days dias"
}

/**
 * The queue over the screens of the planning: the subjects in order, the current one standing out, and the button that
 * moves on. It wraps into lines and never scrolls sideways. Nothing while there is no subject.
 */
@Composable
internal fun PlanBand(model: PlanningModel) {
    val plan = model.plan ?: return
    if (plan.queue.isEmpty()) return
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().background(palette.frame).testTag(PLAN_BAND_TAG)) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            plan.queue.forEachIndexed { index, subject ->
                BandSubject(subject)
                Text(if (index < plan.queue.lastIndex) "→" else "↻", color = palette.muted)
            }
            OutlinedButton(
                { scope.launch { model.advance() } },
                Modifier.testTag("plan-advance"),
                enabled = model.canWrite,
            ) { Text("Avançar") }
            model.undo?.let { last ->
                TextButton(
                    { scope.launch { model.undoAdvance() } },
                    Modifier.testTag("plan-undo"),
                    enabled = model.canWrite,
                ) { Text("Desfazer (${last.title})") }
            }
        }
        model.problem?.takeIf { !model.organizing }?.let {
            Text(
                it,
                Modifier.padding(horizontal = Space.m, vertical = Space.xs).testTag("plan-problem"),
                color = MaterialTheme.colorScheme.error,
            )
        }
        HorizontalDivider()
    }
}

@Composable
private fun BandSubject(subject: SubjectView) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(Corners.control)
    Column(
        Modifier.background(if (subject.current) palette.raised else palette.panel, shape)
            .border(if (subject.current) 2.dp else 1.dp, if (subject.current) palette.accent else palette.line, shape)
            .padding(horizontal = Space.m, vertical = Space.xs)
            .semantics(mergeDescendants = true) {}.testTag("band-${subject.uid}"),
    ) {
        Text(
            if (subject.current) "● atual" else seenLabel(subject.daysSinceSeen),
            color = if (subject.current) palette.accent else palette.muted,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(subject.title, style = MaterialTheme.typography.bodyMedium)
    }
}
