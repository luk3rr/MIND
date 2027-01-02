/*
 * Filename: TaskCard.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.TaskView
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.ContextMenuArea
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/**
 * A task: it opens on a click and shows in short what is written on it. [where] says the subject and the lane when they
 * are not around it. On a board, [moves] lets it be moved with its button and dragged.
 */
@Composable
internal fun TaskCard(
    model: PlanningModel,
    task: TaskView,
    done: Boolean,
    where: String? = null,
    moves: CardMoves? = null,
) {
    val place = moves?.drag?.card(task.uid) ?: Modifier
    moves?.drag?.let { drag -> DisposableEffect(drag, task.uid) { onDispose { drag.forget(task.uid) } } }
    val history = MenuAction("Histórico", "history-${task.uid}", run = { model.boards.showHistory(task.uid) })
    val actions = listOf(history) + moves?.board?.let { moveActions(model, task, it) }.orEmpty()
        .map { MenuAction("Mover para ${it.label}", it.tag, it.enabled, run = it.run) }
    // Where a card can be dragged a long touch lifts it, so only the right button opens the menu there.
    ContextMenuArea(actions = actions, longPress = moves == null) {
        CardFace(model, task, done, place.testTag("task-${task.uid}"), where, moves?.board) {
            model.boards.open(task)
        }
    }
}

/** How a task looks, in its lane or carried above the board; [open] is what a click on it does. */
@Composable
internal fun CardFace(
    model: PlanningModel,
    task: TaskView,
    done: Boolean,
    modifier: Modifier = Modifier,
    where: String? = null,
    board: List<LaneView>? = null,
    open: (() -> Unit)? = null,
) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(Corners.control)
    val click = open?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier
    Column(
        modifier.fillMaxWidth().clip(shape).background(palette.background).border(1.dp, palette.line, shape)
            .then(click).heightIn(min = TOUCH_TARGET).padding(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        where?.let { Text(it, color = palette.muted, style = MaterialTheme.typography.bodySmall) }
        CardTitle(task.id, task.title, MaterialTheme.typography.bodyMedium)
        TaskSummary(task, model.plan?.markers.orEmpty(), done)
        board?.let { MoveButton(model, task, it) }
    }
}

/** One action for each other lane the card may go to, named after the lane. */
@Composable
private fun moveActions(model: PlanningModel, task: TaskView, board: List<LaneView>): List<MenuAction> {
    val scope = rememberCoroutineScope()
    return board.filter { it.uid != task.laneUid }.map { lane ->
        MenuAction(lane.title, "move-${task.uid}-${lane.uid}", enabled = model.canWrite, run = {
            scope.launch { model.boards.move(task.uid, lane.uid) }
        })
    }
}

@Composable
private fun MoveButton(model: PlanningModel, task: TaskView, board: List<LaneView>) {
    val actions = moveActions(model, task, board)
    if (actions.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        ActionMenu(actions, "move-${task.uid}", "Mover para")
    }
}
