/*
 * Filename: BoardScreen.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val LANE_WIDTH = 260.dp

/** Below this width the lanes are stacked, each as wide as the screen. */
private val STACKED_BELOW = 560.dp

internal fun stateName(state: LaneState): String = when (state) {
    LaneState.TODO -> "a fazer"
    LaneState.DOING -> "fazendo"
    LaneState.DONE -> "feito"
}

@Composable
private fun stateColor(state: LaneState): Color = when (state) {
    LaneState.TODO -> LocalPalette.current.muted
    LaneState.DOING -> LocalPalette.current.info
    LaneState.DONE -> LocalPalette.current.success
}

/** The board of a subject: what can be done with the subject itself, and its lanes with their tasks. */
@Composable
internal fun BoardScreen(model: PlanningModel, subject: SubjectView, openWorkspace: (Int) -> Unit) {
    val drag = remember(model, subject.uid) { BoardDrag() }
    SideEffect { drag.lanes = subject.lanes }
    val scroll = rememberScrollState()
    AutoScroll(drag, scroll)
    Box(Modifier.fillMaxWidth().onGloballyPositioned { drag.origin = it.positionInWindow() }) {
        Column(
            Modifier.fillMaxWidth()
                .onGloballyPositioned { drag.viewport = it.boundsInWindow() }
                .verticalScroll(scroll)
                .testTag("board-${subject.uid}"),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) {
            TextButton(model::closeBoard, Modifier.testTag("board-back")) { Text("‹ Ciclo") }
            BoardHeader(model, subject, openWorkspace)
            SubjectProgress(subject)
            Lanes(model, subject, drag)
        }
        CarriedCard(model, drag)
    }
}

@Composable
private fun BoardHeader(model: PlanningModel, subject: SubjectView, openWorkspace: (Int) -> Unit) {
    val concluded = model.plan?.concluded.orEmpty().any { it.uid == subject.uid }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            subject.title,
            Modifier.weight(1f).testTag(SCREEN_TITLE_TAG),
            style = MaterialTheme.typography.headlineMedium,
        )
        SubjectActions(model, subject, concluded)
        subject.workspace?.let { linked ->
            OutlinedButton({ openWorkspace(linked.id) }, Modifier.testTag("board-open-workspace")) {
                Text("Abrir workspace")
            }
        }
        OutlinedButton(
            { model.boards.editPrefix(subject.uid, subject.prefix) },
            Modifier.testTag("board-prefix"),
            enabled = model.canWrite,
        ) { Text(subject.prefix?.let { "Prefixo: $it" } ?: "Definir prefixo") }
        OutlinedButton(
            { model.boards.organizeLanes(subject.uid) },
            Modifier.testTag("board-lanes"),
            enabled = model.canWrite,
        ) { Text("Raias") }
        Button(
            { subject.lanes.firstOrNull()?.let { model.boards.newTask(subject.uid, it.uid) } },
            Modifier.testTag("board-new-task"),
            enabled = model.canWrite,
        ) { Text("Nova tarefa") }
    }
}

/** Where the subject stands in the queue, and what changes it. */
@Composable
private fun SubjectActions(model: PlanningModel, subject: SubjectView, concluded: Boolean) {
    val scope = rememberCoroutineScope()
    if (concluded) {
        OutlinedButton(
            { scope.launch { model.giveBack(subject.uid) } },
            Modifier.testTag("board-return"),
            enabled = model.canWrite,
        ) { Text("Devolver à fila") }
        return
    }
    if (subject.current) {
        Pill("atual", LocalPalette.current.accent)
    } else {
        OutlinedButton(
            { scope.launch { model.studyNow(subject.uid) } },
            Modifier.testTag("board-study-now"),
            enabled = model.canWrite,
        ) { Text("Estudar este agora") }
    }
    OutlinedButton(
        { scope.launch { model.complete(subject.uid) } },
        Modifier.testTag("board-complete"),
        enabled = model.canWrite,
    ) { Text("Concluir assunto") }
}

@Composable
private fun Lanes(model: PlanningModel, subject: SubjectView, drag: BoardDrag) {
    BoxWithConstraints(Modifier.fillMaxWidth().dragsCards(drag, model.canWrite)) {
        val width = if (maxWidth < STACKED_BELOW) maxWidth else LANE_WIDTH
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            subject.lanes.forEach { lane -> Lane(model, subject, lane, drag, width) }
        }
    }
}

@Composable
private fun Lane(model: PlanningModel, subject: SubjectView, lane: LaneView, drag: BoardDrag, width: Dp) {
    val target = if (drag.over == lane.uid) {
        Modifier.border(2.dp, LocalPalette.current.accent, RoundedCornerShape(Corners.panel))
    } else {
        Modifier
    }
    Card(Modifier.width(width).then(drag.lane(lane.uid)).then(target).testTag("lane-${lane.uid}")) {
        Column(Modifier.padding(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                Text(lane.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Pill(stateName(lane.state), stateColor(lane.state))
            }
            LaneTasks(model, subject, lane, drag)
            TextButton(
                { model.boards.newTask(subject.uid, lane.uid) },
                Modifier.testTag("lane-add-${lane.uid}"),
                enabled = model.canWrite,
            ) { Text("+ Tarefa") }
        }
    }
}

/** The cards of a lane, with the space opened where the carried one would land. */
@Composable
private fun LaneTasks(model: PlanningModel, subject: SubjectView, lane: LaneView, drag: BoardDrag) {
    val moves = CardMoves(subject.lanes, drag)
    val tasks = lane.tasks.filter { it.uid != drag.task?.uid }
    val gap = drag.slot?.takeIf { it.laneUid == lane.uid }?.index
    tasks.forEachIndexed { index, task ->
        if (index == gap) DragGap(drag)
        key(task.uid) { TaskCard(model, task, done = lane.state == LaneState.DONE, moves = moves) }
    }
    if (gap != null && gap >= tasks.size) DragGap(drag)
}
