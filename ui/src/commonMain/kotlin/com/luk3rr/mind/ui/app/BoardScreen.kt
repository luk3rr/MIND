/*
 * Filename: BoardScreen.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** The board of a subject, with what can be done with the subject itself. */
@Composable
internal fun BoardScreen(model: PlanningModel, subject: SubjectView, openWorkspace: (Int) -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("board-${subject.uid}"),
        verticalArrangement = Arrangement.spacedBy(Space.l),
    ) {
        TextButton(model::closeBoard, Modifier.testTag("board-back")) { Text("‹ Ciclo") }
        BoardHeader(model, subject, openWorkspace)
    }
}

@Composable
private fun BoardHeader(model: PlanningModel, subject: SubjectView, openWorkspace: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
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
        when {
            subject.current -> Pill("atual", LocalPalette.current.accent)

            !concluded -> OutlinedButton(
                { scope.launch { model.studyNow(subject.uid) } },
                Modifier.testTag("board-study-now"),
                enabled = model.canWrite,
            ) { Text("Estudar este agora") }
        }
        subject.workspace?.let { linked ->
            OutlinedButton({ openWorkspace(linked.id) }, Modifier.testTag("board-open-workspace")) {
                Text("Abrir workspace")
            }
        }
        if (concluded) {
            OutlinedButton(
                { scope.launch { model.giveBack(subject.uid) } },
                Modifier.testTag("board-return"),
                enabled = model.canWrite,
            ) { Text("Devolver à fila") }
        } else {
            OutlinedButton(
                { scope.launch { model.complete(subject.uid) } },
                Modifier.testTag("board-complete"),
                enabled = model.canWrite,
            ) { Text("Concluir assunto") }
        }
    }
}
