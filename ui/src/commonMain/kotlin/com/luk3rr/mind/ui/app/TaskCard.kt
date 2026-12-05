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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.TaskView
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private const val CARRIED = 0.5f

private fun List<LaneView>.isDone(task: TaskView) = any { it.uid == task.laneUid && it.state == LaneState.DONE }

/** A task on a board: it opens on a click, moves with its button and can be dragged with the mouse. */
@Composable
internal fun TaskCard(model: PlanningModel, task: TaskView, board: List<LaneView>, drag: BoardDrag) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(Corners.control)
    Column(
        Modifier.fillMaxWidth().alpha(if (drag.task?.uid == task.uid) CARRIED else 1f)
            .clip(shape).background(palette.background).border(1.dp, palette.line, shape)
            .clickable(role = Role.Button) { model.boards.open(task) }
            .draggedBy(drag, task, model.canWrite)
            .heightIn(min = TOUCH_TARGET).padding(Space.s).testTag("task-${task.uid}"),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Text(task.title, style = MaterialTheme.typography.bodyMedium)
        TaskSummary(task, model.plan?.markers.orEmpty(), done = board.isDone(task))
        MoveButton(model, task, board)
    }
}

@Composable
private fun MoveButton(model: PlanningModel, task: TaskView, board: List<LaneView>) {
    val scope = rememberCoroutineScope()
    val actions = board.filter { it.uid != task.laneUid }.map { lane ->
        MenuAction(lane.title, "move-${task.uid}-${lane.uid}", enabled = model.canWrite, run = {
            scope.launch { model.boards.move(task.uid, lane.uid) }
        })
    }
    if (actions.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        ActionMenu(actions, "move-${task.uid}", "Mover para")
    }
}
