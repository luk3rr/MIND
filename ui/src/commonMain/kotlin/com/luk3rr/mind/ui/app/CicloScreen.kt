/*
 * Filename: CicloScreen.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val SUBJECT_WIDTH = 260.dp

/** The cycle: the subjects of the queue in order. */
@Composable
internal fun CicloScreen(model: PlanningModel) {
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Space.l),
    ) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Ciclo",
                Modifier.weight(1f).testTag(SCREEN_TITLE_TAG),
                style = MaterialTheme.typography.headlineMedium,
            )
            val plan = model.plan
            if (plan != null && plan.subjects.isNotEmpty()) {
                OutlinedButton(model::organize, Modifier.testTag("plan-organize"), enabled = model.canWrite) {
                    Text("Organizar fila")
                }
                Button(model::organize, Modifier.testTag("plan-new-subject"), enabled = model.canWrite) {
                    Text("Novo assunto")
                }
            }
        }
        when (val state = model.state) {
            PlanningState.Loading -> Text("Carregando…", color = MaterialTheme.colorScheme.onSurfaceVariant)

            is PlanningState.Failed -> Notice(
                "Não foi possível abrir o planejamento",
                "${state.message} Nada foi alterado.",
                "plan-failed",
            ) {
                Button({ scope.launch { model.retry() } }, Modifier.testTag("plan-retry")) { Text("Tentar de novo") }
            }

            is PlanningState.Ready -> Subjects(model, state.plan)
        }
    }
}

@Composable
private fun Subjects(model: PlanningModel, plan: PlanView) {
    when {
        plan.subjects.isEmpty() -> Notice(
            "Nenhum assunto ainda",
            "Um assunto é qualquer coisa que você queira acompanhar. Crie o primeiro e a faixa aparece no topo.",
            "plan-empty",
        ) {
            Button(model::organize, Modifier.testTag("plan-first-subject"), enabled = model.canWrite) {
                Text("Criar o primeiro assunto")
            }
        }

        plan.queue.isEmpty() -> Notice(
            "A fila acabou",
            "Todos os assuntos foram concluídos. Devolva um à fila ou crie outro.",
            "plan-finished",
        ) {}

        else -> FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            plan.queue.forEachIndexed { index, subject -> SubjectPanel(model, index + 1, subject) }
        }
    }
    if (plan.concluded.isNotEmpty()) Concluded(model, plan.concluded)
}

@Composable
private fun SubjectPanel(model: PlanningModel, position: Int, subject: SubjectView) {
    val palette = LocalPalette.current
    Card(Modifier.width(SUBJECT_WIDTH).testTag("subject-${subject.uid}")) {
        Row(
            Modifier.fillMaxWidth().padding(Space.s),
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

/** A panel that says what the screen has instead of subjects, and what can be done about it. */
@Composable
private fun Notice(title: String, text: String, tag: String, action: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            action()
        }
    }
}
