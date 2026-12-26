/*
 * Filename: CicloScreen.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.PlanFilter
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.core.planning.matches
import com.luk3rr.mind.core.planning.placedTasks
import com.luk3rr.mind.core.planning.within
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val SUBJECT_WIDTH = 260.dp

/** The cycle: the subjects of the queue in order, each with how far it is and its tasks. */
@Composable
internal fun CicloScreen(model: PlanningModel) {
    // Lazy, so that a large planning only draws the subjects in sight.
    LazyVerticalStaggeredGrid(
        StaggeredGridCells.Adaptive(SUBJECT_WIDTH),
        Modifier.fillMaxSize().testTag("cycle"),
        verticalItemSpacing = Space.m,
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        across("title") { CycleTitle(model) }
        if (model.backup.run { busy || notice != null || problem != null }) {
            across("backup") { PlanBackupNotices(model.backup) }
        }
        val plan = model.plan
        when {
            plan == null -> across("state") { PlanNotReady(model) { ImportBackupButton(model) } }
            plan.subjects.isEmpty() -> across("empty") { NoSubjects(model) }
            else -> subjects(model, plan)
        }
    }
}

/** An item as wide as the screen. */
private fun LazyStaggeredGridScope.across(key: String, content: @Composable () -> Unit) {
    item(key, span = StaggeredGridItemSpan.FullLine) { content() }
}

private fun LazyStaggeredGridScope.subjects(model: PlanningModel, plan: PlanView) {
    across("filters") { PlanFilterBar(model, plan) }
    val filter = model.filter.within(plan)
    val found = plan.placedTasks().filter(filter::matches).groupBy { it.subject.uid }
    if (plan.queue.isEmpty()) {
        across("finished") {
            PlanNotice(
                "A fila acabou",
                "Todos os assuntos foram concluídos. Devolva um à fila ou crie outro.",
                "plan-finished",
            )
        }
    }
    val shown = plan.queue.withIndex().filter {
        (filter.subjectUid == null || it.value.uid == filter.subjectUid) &&
            (filter.collectionUid == null || filter.collectionUid in it.value.collectionUids)
    }
    items(shown, key = { it.value.uid }) { (index, subject) ->
        val tasks = found[subject.uid].orEmpty()
        SubjectPanel(model, index + 1, subject) {
            tasks.forEach { TaskCard(model, it.task, done = it.lane.state == LaneState.DONE) }
            if (tasks.isEmpty() && filter != PlanFilter() && subject.tasks.isNotEmpty()) {
                Text(
                    "Nenhuma tarefa neste filtro.",
                    color = LocalPalette.current.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
    if (plan.concluded.isNotEmpty()) across("concluded") { Concluded(model, plan.concluded) }
}

@Composable
private fun CycleTitle(model: PlanningModel) {
    PlanTitle("Ciclo") {
        if (model.plan?.subjects.orEmpty().isNotEmpty()) {
            OutlinedButton({ model.organize() }, Modifier.testTag("plan-organize"), enabled = model.canWrite) {
                Text("Organizar fila")
            }
            Button({
                model.organize(newSubject = true)
            }, Modifier.testTag("plan-new-subject"), enabled = model.canWrite) {
                Text("Novo assunto")
            }
            PlanBackupMenu(model)
        }
    }
}

@Composable
private fun NoSubjects(model: PlanningModel) {
    PlanNotice(
        "Nenhum assunto ainda",
        "Um assunto é qualquer coisa que você queira acompanhar. Crie o primeiro e a faixa aparece no topo. " +
            "Se já tem um backup do planejamento, importe-o.",
        "plan-empty",
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Button({
                model.organize(newSubject = true)
            }, Modifier.testTag("plan-first-subject"), enabled = model.canWrite) {
                Text("Criar o primeiro assunto")
            }
            ImportBackupButton(model)
        }
    }
}

@Composable
private fun SubjectPanel(model: PlanningModel, position: Int, subject: SubjectView, tasks: @Composable () -> Unit) {
    val palette = LocalPalette.current
    val current = if (subject.current) {
        Modifier.border(2.dp, palette.accent, RoundedCornerShape(Corners.panel))
    } else {
        Modifier
    }
    Card(Modifier.fillMaxWidth().then(current).testTag("subject-${subject.uid}")) {
        Column(Modifier.padding(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                Box(Modifier.weight(1f)) {
                    TextButton({ model.openBoard(subject.uid) }, Modifier.testTag("open-board-${subject.uid}")) {
                        Text("$position. ${subject.title}", style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (subject.current) {
                    Pill("atual", palette.accent)
                } else {
                    Text(
                        seenLabel(subject.daysSinceSeen),
                        color = palette.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            SubjectProgress(subject)
            tasks()
        }
    }
}

@Composable
private fun Concluded(model: PlanningModel, subjects: List<SubjectView>) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth().testTag("plan-concluded")) {
        Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text("Concluídos", style = MaterialTheme.typography.titleMedium)
            subjects.forEach { subject ->
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton({ model.openBoard(subject.uid) }, Modifier.testTag("open-board-${subject.uid}")) {
                        Text(subject.title)
                    }
                    Text(
                        seenLabel(subject.daysSinceSeen),
                        Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(
                        { scope.launch { model.giveBack(subject.uid) } },
                        Modifier.testTag("return-${subject.uid}"),
                        enabled = model.canWrite,
                    ) { Text("Devolver à fila") }
                }
            }
        }
    }
}
