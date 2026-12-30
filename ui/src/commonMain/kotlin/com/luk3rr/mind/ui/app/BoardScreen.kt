/*
 * Filename: BoardScreen.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.PlanSearch
import com.luk3rr.mind.core.planning.PlanSort
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.core.planning.TaskView
import com.luk3rr.mind.core.planning.foundLanes
import com.luk3rr.mind.core.planning.inOrderOf
import com.luk3rr.mind.core.planning.within
import com.luk3rr.mind.ui.controls.BackLink
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.FoldButton
import com.luk3rr.mind.ui.controls.HorizontalScrollbar
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val LANE_MIN_WIDTH = 260.dp
private val LANE_MAX_WIDTH = 440.dp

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
    val plan = model.plan ?: return
    val filter = model.filter.within(plan)
    // A card is carried among the cards in sight.
    val lanes = subject.foundLanes(filter, PlanSearch(model.search, plan.markers), model.sort)
    val sort = model.sort
    SideEffect {
        drag.lanes = lanes
        drag.folded = { !model.laneOpen(it) }
        drag.placed = if (sort == PlanSort.MANUAL) null else { task, lane -> sortedPlace(lanes, sort, task, lane) }
    }
    val scroll = rememberScrollState()
    val across = rememberScrollState()
    AutoScroll(drag, scroll)
    AutoScroll(drag, across, Orientation.Horizontal)
    Box(Modifier.fillMaxWidth().onGloballyPositioned { drag.origin = it.positionInWindow() }) {
        Column(
            Modifier.fillMaxWidth()
                .onGloballyPositioned { drag.viewport = it.boundsInWindow() }
                .verticalScroll(scroll)
                .testTag("board-${subject.uid}"),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) {
            BackLink("Ciclo", "board-back", onBack = model::closeBoard)
            BoardHeader(model, subject, openWorkspace)
            SubjectProgress(subject)
            PlanFilterBar(model, plan, subject.lanes.map { laneFold(it.uid) }, board = subject)
            Lanes(model, subject, lanes, drag, across)
        }
        HorizontalScrollbar(across, Modifier.align(Alignment.BottomCenter).fillMaxWidth().testTag("board-scrollbar"))
        CarriedCard(model, drag) {
            // Sorted, only the lane is chosen: the manual order keeps the card at its end.
            if (sort == PlanSort.MANUAL) {
                model.boards.place(it.taskUid, it.laneUid, it.place)
            } else {
                model.boards.move(it.taskUid, it.laneUid)
            }
        }
    }
}

/** Where [task] shows in a lane of a sorted board: where it is in its own, or where its date puts it in another. */
private fun sortedPlace(lanes: List<LaneView>, sort: PlanSort, task: TaskView, laneUid: String): Int? {
    val tasks = lanes.firstOrNull { it.uid == laneUid }?.tasks ?: return null
    val there = if (task.laneUid == laneUid) tasks else (tasks + task).inOrderOf(sort) { it }
    return there.indexOfFirst { it.uid == task.uid }.takeIf { it >= 0 }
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
            // As wide as the name asks, so that the actions go to the next line before the name is squeezed.
            Modifier.weight(1f).width(IntrinsicSize.Max).testTag(SCREEN_TITLE_TAG),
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

/**
 * The lanes side by side, sharing the width of the board between a least and a most; the ones that do not fit at the
 * least are reached by scrolling across. A narrow screen stacks them instead.
 */
@Composable
private fun Lanes(
    model: PlanningModel,
    subject: SubjectView,
    lanes: List<LaneView>,
    drag: BoardDrag,
    across: ScrollState,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < STACKED_BELOW) {
            val full = maxWidth
            Column(Modifier.dragsCards(drag, model.canWrite), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                lanes.forEach { lane -> Lane(model, subject, lanes, lane, drag, full) }
            }
        } else {
            val count = lanes.size.coerceAtLeast(1)
            // Whole pixels, rounded down, so that lanes which fit never leave a pixel to scroll.
            val share = with(LocalDensity.current) {
                ((constraints.maxWidth - Space.m.roundToPx() * (count - 1)) / count).toDp()
            }
            val width = share.coerceIn(LANE_MIN_WIDTH, LANE_MAX_WIDTH)
            // The drag sits inside the scroll, so that it takes a held finger before the scroll does.
            // Room under the lanes for the scroll bar, which is drawn over the bottom of the board.
            val room = if (across.maxValue in 1..<Int.MAX_VALUE) Space.l else 0.dp
            Row(
                Modifier.horizontalScroll(across).dragsCards(drag, model.canWrite).padding(bottom = room),
                horizontalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                lanes.forEach { lane -> Lane(model, subject, lanes, lane, drag, width) }
            }
        }
    }
}

@Composable
private fun Lane(
    model: PlanningModel,
    subject: SubjectView,
    lanes: List<LaneView>,
    lane: LaneView,
    drag: BoardDrag,
    width: Dp,
) {
    val target = if (drag.over == lane.uid) {
        Modifier.border(2.dp, LocalPalette.current.accent, RoundedCornerShape(Corners.panel))
    } else {
        Modifier
    }
    val open = model.laneOpen(lane.uid)
    Card(Modifier.width(width).then(drag.lane(lane.uid)).then(target).testTag("lane-${lane.uid}")) {
        Column(Modifier.padding(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                FoldButton(
                    open,
                    lane.title,
                    { model.folds.toggle(laneFold(lane.uid)) },
                    Modifier.testTag("fold-${lane.uid}"),
                )
                Text(lane.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(
                    "${lane.tasks.size}",
                    Modifier.testTag("lane-count-${lane.uid}"),
                    color = LocalPalette.current.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                Pill(stateName(lane.state), stateColor(lane.state))
            }
            if (open) {
                LaneTasks(model, lanes, lane, drag)
                TextButton(
                    { model.boards.newTask(subject.uid, lane.uid) },
                    Modifier.testTag("lane-add-${lane.uid}"),
                    enabled = model.canWrite,
                ) { Text("+ Tarefa") }
            } else if (drag.slot?.laneUid == lane.uid) {
                // A folded lane still takes a card, which goes to its end.
                DragGap(drag)
            }
        }
    }
}

/** The cards of a lane, with the space opened where the carried one would land. */
@Composable
private fun LaneTasks(model: PlanningModel, board: List<LaneView>, lane: LaneView, drag: BoardDrag) {
    val moves = CardMoves(board, drag)
    val tasks = lane.tasks.filter { it.uid != drag.task?.uid }
    val gap = drag.slot?.takeIf { it.laneUid == lane.uid }?.index
    tasks.forEachIndexed { index, task ->
        if (index == gap) DragGap(drag)
        key(task.uid) { TaskCard(model, task, done = lane.state == LaneState.DONE, moves = moves) }
    }
    if (gap != null && gap >= tasks.size) DragGap(drag)
}
