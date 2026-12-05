/*
 * Filename: PlanBand.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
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
 * moves on. It wraps into lines and never scrolls sideways, and folds into one line. Nothing while there is no subject.
 */
@Composable
internal fun PlanBand(model: PlanningModel, openBoard: (String) -> Unit) {
    val plan = model.plan ?: return
    if (plan.subjects.isEmpty()) return
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth().background(palette.frame).testTag(PLAN_BAND_TAG)) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (plan.queue.isEmpty()) {
                Text("A fila acabou: todos os assuntos foram concluídos.", Modifier.weight(1f), color = palette.muted)
                TextButton(model::organize, Modifier.testTag("band-organize"), enabled = model.canWrite) {
                    Text("Organizar fila")
                }
                Undo(model)
                ReviewUndoButton(model)
            } else {
                if (model.bandFolded) Folded(plan, openBoard) else Unfolded(plan, openBoard)
                Moves(model)
            }
        }
        model.problem?.takeIf { !model.organizing && model.deleting == null && !model.boards.dialogOpen }?.let {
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
private fun FlowRowScope.Unfolded(plan: PlanView, openBoard: (String) -> Unit) {
    plan.queue.forEachIndexed { index, subject ->
        BandSubject(subject, openBoard)
        Text(if (index < plan.queue.lastIndex) "→" else "↻", color = LocalPalette.current.muted)
    }
}

/** The band in one line: the current subject and the one after it. */
@Composable
private fun FlowRowScope.Folded(plan: PlanView, openBoard: (String) -> Unit) {
    val current = plan.current ?: return
    TextButton({ openBoard(current.uid) }, Modifier.testTag("band-${current.uid}")) {
        Text("● Atual: ${current.title}")
    }
    Text(
        plan.next?.let { "· depois: ${it.title}" }.orEmpty(),
        Modifier.weight(1f),
        color = LocalPalette.current.muted,
    )
}

@Composable
private fun Moves(model: PlanningModel) {
    val scope = rememberCoroutineScope()
    OutlinedButton(
        { scope.launch { model.advance() } },
        Modifier.testTag("plan-advance"),
        enabled = model.canWrite,
    ) { Text("Avançar") }
    Undo(model)
    ReviewUndoButton(model)
    TextButton({ scope.launch { model.fold(!model.bandFolded) } }, Modifier.testTag("plan-fold")) {
        Text(if (model.bandFolded) "Abrir faixa ▾" else "Recolher ▴")
    }
}

@Composable
private fun Undo(model: PlanningModel) {
    val scope = rememberCoroutineScope()
    model.undo?.let { last ->
        TextButton(
            { scope.launch { model.undoAdvance() } },
            Modifier.testTag("plan-undo"),
            enabled = model.canWrite,
        ) { Text("Desfazer (${last.title})") }
    }
}

@Composable
private fun ReviewUndoButton(model: PlanningModel) {
    val scope = rememberCoroutineScope()
    model.boards.reviewed?.let { last ->
        TextButton(
            { scope.launch { model.boards.undoReview() } },
            Modifier.testTag("review-undo"),
            enabled = model.canWrite,
        ) { Text("Desfazer revisão (${last.title})") }
    }
}

@Composable
private fun BandSubject(subject: SubjectView, openBoard: (String) -> Unit) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(Corners.control)
    Column(
        Modifier.clip(shape).background(if (subject.current) palette.raised else palette.panel)
            .border(if (subject.current) 2.dp else 1.dp, if (subject.current) palette.accent else palette.line, shape)
            .clickable(role = Role.Button) { openBoard(subject.uid) }
            .heightIn(min = TOUCH_TARGET).padding(horizontal = Space.m, vertical = Space.xs)
            .testTag("band-${subject.uid}"),
    ) {
        Text(
            if (subject.current) "● atual" else seenLabel(subject.daysSinceSeen),
            color = if (subject.current) palette.accent else palette.muted,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(subject.title, style = MaterialTheme.typography.bodyMedium)
    }
}
