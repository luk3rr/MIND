/*
 * Filename: TarefasScreen.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.PlacedTask
import com.luk3rr.mind.core.planning.PlanSearch
import com.luk3rr.mind.core.planning.PlanSort
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.TaskView
import com.luk3rr.mind.core.planning.foundTasks
import com.luk3rr.mind.core.planning.inOrderOf
import com.luk3rr.mind.core.planning.placedTasks
import com.luk3rr.mind.core.planning.within
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.FoldButton
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

/** Below this width the three states are one list; above it, three columns. */
private val COLUMNS_FROM = 720.dp

private const val GAP = "gap"

private val STATE_FOLDS = LaneState.entries.map(::stateFold)

private fun columnName(state: LaneState): String = when (state) {
    LaneState.TODO -> "A fazer"
    LaneState.DOING -> "Fazendo"
    LaneState.DONE -> "Feito"
}

/** Every task of every subject, by the state of its lane. */
@Composable
internal fun TarefasScreen(model: PlanningModel) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.m)) {
        val plan = model.plan
        if (plan == null) {
            PlanTitle("Tarefas")
            PlanNotReady(model)
            return@Column
        }
        val all = remember(plan) { plan.placedTasks() }
        val found = remember(all, model.filter, model.search, model.sort) {
            plan.foundTasks(model.filter.within(plan), PlanSearch(model.search, plan.markers), model.sort)
        }
        PlanTitle("Tarefas") {
            Text(
                "${found.size} de ${all.size}",
                Modifier.testTag("tasks-count"),
                color = LocalPalette.current.muted,
            )
            NewTaskButton(model, plan)
        }
        ByState(model, plan, found)
    }
}

/** A new task starts in the subject the list is filtered by, or else the current one; the dialog changes it. */
@Composable
private fun NewTaskButton(model: PlanningModel, plan: PlanView) {
    val filtered = model.filter.within(plan).subjectUid
    val subject = plan.subjects.firstOrNull { it.uid == filtered }
        ?: plan.subjects.firstOrNull { it.current }
        ?: plan.subjects.firstOrNull()
        ?: return
    val lane = subject.lanes.firstOrNull() ?: return
    Button(
        { model.boards.newTask(subject.uid, lane.uid) },
        Modifier.testTag("tasks-new"),
        enabled = model.canWrite,
    ) { Text("Nova tarefa") }
}

@Composable
private fun ByState(model: PlanningModel, plan: PlanView, found: List<PlacedTask>) {
    val states = remember(found) { found.groupBy { it.lane.state } }
    val drag = remember(model) { BoardDrag() }
    SideEffect {
        drag.lanes = LaneState.entries.map { state -> asLane(state, states[state].orEmpty()) }
        drag.placed = { task, column -> placeInState(plan, found, task, LaneState.valueOf(column), model.sort) }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth < COLUMNS_FROM) {
            // One list: the states are too far apart to drag between, so "Mover para" moves.
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                item("filters") { PlanFilterBar(model, plan, STATE_FOLDS) }
                LaneState.entries.forEach { state -> column(model, drag, state, states[state].orEmpty()) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                PlanFilterBar(model, plan, STATE_FOLDS)
                Columns(model, plan, drag, states)
            }
        }
    }
}

/** The three states side by side; a card dragged to another one goes to the first lane of that state of its subject. */
@Composable
private fun Columns(model: PlanningModel, plan: PlanView, drag: BoardDrag, states: Map<LaneState, List<PlacedTask>>) {
    Box(Modifier.fillMaxSize().onGloballyPositioned { drag.origin = it.positionInWindow() }) {
        Row(
            Modifier.fillMaxSize()
                .onGloballyPositioned { drag.viewport = it.boundsInWindow() }
                .dragsCards(drag, model.canWrite),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalAlignment = Alignment.Top,
        ) {
            LaneState.entries.forEach { state ->
                StateColumn(model, drag, state, states[state].orEmpty(), Modifier.weight(1f))
            }
        }
        val carried = drag.task
        CarriedCard(
            model,
            drag,
            board = carried?.let { plan.subject(it.subjectUid) }?.lanes.orEmpty(),
            done = { task -> plan.stateOf(task) == LaneState.DONE },
        ) { landing ->
            val task = carried ?: return@CarriedCard
            val state = LaneState.valueOf(landing.laneUid)
            val lane = plan.subject(task.subjectUid)?.lanes?.firstOrNull { it.state == state }
            lane?.let { model.boards.move(task.uid, it.uid) }
        }
    }
}

@Composable
private fun StateColumn(
    model: PlanningModel,
    drag: BoardDrag,
    state: LaneState,
    tasks: List<PlacedTask>,
    modifier: Modifier,
) {
    val list = rememberLazyListState()
    val open = model.stateOpen(state)
    val gap = drag.slot?.takeIf { drag.task != null && it.laneUid == state.name }?.index
    // The place a card will land in is brought into sight, so that it settles where it will be.
    LaunchedEffect(gap) {
        if (gap != null && list.layoutInfo.visibleItemsInfo.none { it.key == GAP }) list.scrollToItem(gap)
    }
    val target = if (drag.over == state.name) {
        Modifier.border(2.dp, LocalPalette.current.accent, RoundedCornerShape(Corners.panel))
    } else {
        Modifier
    }
    // A folded column is only as tall as its head.
    val height = if (open) Modifier.fillMaxHeight() else Modifier
    Card(modifier.then(height).then(drag.lane(state.name)).then(target)) {
        LazyColumn(
            Modifier.then(if (open) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).padding(Space.s),
            state = list,
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) { column(model, drag, state, tasks) }
    }
}

/** The tasks of one state, drawn only as they come into sight, with the space where a carried card would land. */
private fun LazyListScope.column(model: PlanningModel, drag: BoardDrag, state: LaneState, tasks: List<PlacedTask>) {
    val open = model.stateOpen(state)
    val shown = tasks.filter { it.task.uid != drag.task?.uid }
    val gap = drag.slot?.takeIf { drag.task != null && it.laneUid == state.name }?.index?.coerceAtMost(shown.size)
    item("title-$state") {
        Row(
            Modifier.fillMaxWidth().testTag("state-$state"),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoldButton(
                open,
                columnName(state),
                { model.folds.toggle(stateFold(state)) },
                Modifier.testTag("fold-state-$state"),
                enabled = model.search.isBlank(),
            )
            Text(columnName(state), style = MaterialTheme.typography.titleMedium)
            Text("${tasks.size}", color = LocalPalette.current.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (!open) {
        if (gap != null) item(GAP) { DragGap(drag) }
        return
    }
    if (tasks.isEmpty() && gap == null) {
        item("empty-$state") {
            Text("Nenhuma tarefa.", color = LocalPalette.current.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    val before = if (gap == null) shown else shown.subList(0, gap)
    items(before, key = { it.task.uid }) { placed -> StateCard(model, drag, state, placed) }
    if (gap != null) {
        item(GAP) { DragGap(drag) }
        items(shown.subList(gap, shown.size), key = { it.task.uid }) { placed -> StateCard(model, drag, state, placed) }
    }
}

@Composable
private fun StateCard(model: PlanningModel, drag: BoardDrag, state: LaneState, placed: PlacedTask) {
    TaskCard(
        model,
        placed.task,
        done = state == LaneState.DONE,
        where = "${placed.subject.title} · ${placed.lane.title}",
        moves = CardMoves(placed.subject.lanes, drag),
    )
}

/** A column of the screen as the drag sees it: a lane named after its state. */
private fun asLane(state: LaneState, tasks: List<PlacedTask>) =
    LaneView(state.name, columnName(state), state, tasks.map { it.task })

private fun PlanView.stateOf(task: TaskView): LaneState? =
    subject(task.subjectUid)?.lanes?.firstOrNull { lane -> lane.tasks.any { it.uid == task.uid } }?.state

/**
 * Where a carried task would be among the tasks of [state]: after those of the subjects before its own and of the
 * lanes of its subject up to the one it would go to. `null` when its subject has no lane of that state.
 */
private fun placeInState(
    plan: PlanView,
    found: List<PlacedTask>,
    task: TaskView,
    state: LaneState,
    sort: PlanSort,
): Int? {
    val order = plan.placedTasks().map { it.subject.uid }.distinct()
    val lanes = plan.subject(task.subjectUid)?.lanes.orEmpty()
    // In its own column the card stays where it is.
    val current = plan.stateOf(task)
    val others = found.filter { it.lane.state == state }
    if (current == state) return others.indexOfFirst { it.task.uid == task.uid }.takeIf { it >= 0 }
    val lane = lanes.indexOfFirst { it.state == state }.takeIf { it >= 0 } ?: return null
    val subject = order.indexOf(task.subjectUid)
    fun before(other: PlacedTask): Boolean {
        val at = order.indexOf(other.subject.uid)
        return at < subject || (at == subject && lanes.indexOfFirst { it.uid == other.lane.uid } <= lane)
    }
    if (sort == PlanSort.MANUAL) return others.count(::before)
    // Sorted: in the manual order first, where the card would be among the ones it ties with, and then by date.
    val shown = others.map { it.task.uid }.toSet()
    val manual = plan.placedTasks().filter { it.task.uid in shown }
    val (earlier, later) = manual.partition(::before)
    return (earlier.map { it.task } + task + later.map { it.task }).inOrderOf(sort) { it }
        .indexOfFirst { it.uid == task.uid }
}
