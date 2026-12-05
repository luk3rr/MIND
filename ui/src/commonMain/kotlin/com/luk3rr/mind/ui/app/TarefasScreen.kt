/*
 * Filename: TarefasScreen.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.PlacedTask
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.matches
import com.luk3rr.mind.core.planning.placedTasks
import com.luk3rr.mind.core.planning.within
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

/** Below this width the three states are one list; above it, three columns. */
private val COLUMNS_FROM = 720.dp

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
        val found = remember(all, model.filter) { all.filter(model.filter.within(plan)::matches) }
        PlanTitle("Tarefas") {
            Text(
                "${found.size} de ${all.size}",
                Modifier.testTag("tasks-count"),
                color = LocalPalette.current.muted,
            )
        }
        ByState(model, plan, found)
    }
}

@Composable
private fun ByState(model: PlanningModel, plan: PlanView, found: List<PlacedTask>) {
    val states = remember(found) { found.groupBy { it.lane.state } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth < COLUMNS_FROM) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                item("filters") { PlanFilterBar(model, plan) }
                LaneState.entries.forEach { state -> column(model, state, states[state].orEmpty()) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                PlanFilterBar(model, plan)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.Top) {
                    LaneState.entries.forEach { state ->
                        Card(Modifier.weight(1f).fillMaxHeight()) {
                            LazyColumn(
                                Modifier.fillMaxWidth().padding(Space.s),
                                verticalArrangement = Arrangement.spacedBy(Space.s),
                            ) { column(model, state, states[state].orEmpty()) }
                        }
                    }
                }
            }
        }
    }
}

/** The tasks of one state, drawn only as they come into sight. */
private fun LazyListScope.column(model: PlanningModel, state: LaneState, tasks: List<PlacedTask>) {
    item("title-$state") {
        Row(
            Modifier.fillMaxWidth().testTag("state-$state"),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(columnName(state), style = MaterialTheme.typography.titleMedium)
            Text("${tasks.size}", color = LocalPalette.current.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (tasks.isEmpty()) {
        item("empty-$state") {
            Text("Nenhuma tarefa.", color = LocalPalette.current.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    items(tasks, key = { it.task.uid }) { placed ->
        TaskCard(
            model,
            placed.task,
            done = state == LaneState.DONE,
            where = "${placed.subject.title} · ${placed.lane.title}",
        )
    }
}
