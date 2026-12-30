/*
 * Filename: PlanBand.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.ui.controls.NameTip
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.rememberCutText
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val BUTTONS_BESIDE_FROM = 600.dp
private val CURRENT_MAX_WIDTH = 320.dp
private val FINGER_TARGET = 48.dp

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
 * moves on. It is one row that scrolls sideways when it does not fit, and folds into one line. Nothing while there is
 * no subject.
 */
@Composable
internal fun PlanBand(model: PlanningModel, openBoard: (String) -> Unit) {
    val plan = model.plan ?: return
    if (plan.subjects.isEmpty()) return
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth().background(palette.frame).testTag(PLAN_BAND_TAG)) {
        val around = Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s)
        when {
            plan.queue.isEmpty() -> Finished(model, around)
            model.bandFolded -> Folded(model, plan, openBoard)
            else -> Unfolded(model, plan, openBoard, around)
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

/** The whole queue, with the buttons beside it where there is room and under it on a narrow screen. */
@Composable
private fun Unfolded(model: PlanningModel, plan: PlanView, openBoard: (String) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        if (maxWidth < BUTTONS_BESIDE_FROM) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                QueueRow(plan, openBoard, Modifier.fillMaxWidth())
                Buttons(model)
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                QueueRow(plan, openBoard, Modifier.weight(1f))
                Buttons(model)
            }
        }
    }
}

@Composable
private fun Buttons(model: PlanningModel) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { Moves(model) }
}

@Composable
private fun Finished(model: PlanningModel, modifier: Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "A fila acabou: todos os assuntos foram concluídos.",
            Modifier.weight(1f),
            color = LocalPalette.current.muted,
        )
        TextButton(model::organize, Modifier.testTag("band-organize"), enabled = model.canWrite) {
            Text("Organizar fila")
        }
        Undo(model, named = true)
    }
}

/**
 * The band in one line, no taller than a button: the current subject, cut short when it does not fit, the one after it
 * where there is room, and the buttons.
 */
@Composable
private fun Folded(model: PlanningModel, plan: PlanView, openBoard: (String) -> Unit) {
    // A finger's button already fills the line; a pointer's one needs some air around it.
    val margin = if (TOUCH_TARGET < FINGER_TARGET) Space.xs else 0.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= BUTTONS_BESIDE_FROM
        Row(
            Modifier.padding(horizontal = Space.m, vertical = margin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                plan.current?.let { current ->
                    Box(
                        Modifier.widthIn(max = CURRENT_MAX_WIDTH).heightIn(min = TOUCH_TARGET)
                            .clickable(role = Role.Button) { openBoard(current.uid) }
                            .testTag("band-${current.uid}"),
                        contentAlignment = Alignment.CenterStart,
                    ) { OneLine("● ${current.title}", MaterialTheme.colorScheme.primary) }
                }
                plan.next?.takeIf { wide }?.let {
                    OneLine("· depois: ${it.title}", LocalPalette.current.muted, Modifier.weight(1f))
                }
            }
            Undo(model, named = false)
            Advance(model)
            FoldToggle(model)
        }
    }
}

@Composable
private fun OneLine(text: String, color: Color, modifier: Modifier = Modifier) {
    val cut = rememberCutText(text)
    NameTip(text, cut, modifier) {
        Text(text, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, onTextLayout = cut::read)
    }
}

@Composable
private fun Moves(model: PlanningModel) {
    Advance(model)
    Undo(model, named = true)
    FoldToggle(model)
}

@Composable
private fun Advance(model: PlanningModel) {
    val scope = rememberCoroutineScope()
    OutlinedButton(
        { scope.launch { model.advance() } },
        Modifier.testTag("plan-advance"),
        enabled = model.canWrite,
    ) { Text("Avançar") }
}

/** Folds the band or opens it; folded, the button is only the arrow. */
@Composable
private fun FoldToggle(model: PlanningModel) {
    val scope = rememberCoroutineScope()
    val folded = model.bandFolded
    TextButton(
        { scope.launch { model.fold(!folded) } },
        Modifier.testTag("plan-fold").semantics { if (folded) contentDescription = "Abrir faixa" },
    ) { Text(if (folded) "▾" else "Recolher ▴") }
}

/** Takes the last move back; [named] says which subject comes back, where there is room for it. */
@Composable
private fun Undo(model: PlanningModel, named: Boolean) {
    val scope = rememberCoroutineScope()
    model.undo?.let { last ->
        TextButton(
            { scope.launch { model.undoAdvance() } },
            Modifier.testTag("plan-undo"),
            enabled = model.canWrite,
        ) { Text(if (named) "Desfazer (${last.title})" else "Desfazer") }
    }
}
