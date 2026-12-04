/*
 * Filename: CicloScreen.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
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
            if (plan != null && plan.queue.isNotEmpty()) {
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
    if (model.organizing) QueueDialog(model)
}

@Composable
private fun Subjects(model: PlanningModel, plan: PlanView) {
    if (plan.queue.isEmpty()) {
        Notice(
            "Nenhum assunto ainda",
            "Um assunto é qualquer coisa que você queira acompanhar. Crie o primeiro e a faixa aparece no topo.",
            "plan-empty",
        ) {
            Button(model::organize, Modifier.testTag("plan-first-subject"), enabled = model.canWrite) {
                Text("Criar o primeiro assunto")
            }
        }
    } else {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            plan.queue.forEachIndexed { index, subject -> SubjectPanel(index + 1, subject) }
        }
    }
}

@Composable
private fun SubjectPanel(position: Int, subject: SubjectView) {
    val palette = LocalPalette.current
    Card(Modifier.width(SUBJECT_WIDTH).testTag("subject-${subject.uid}")) {
        Row(
            Modifier.fillMaxWidth().padding(Space.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Text("$position. ${subject.title}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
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
