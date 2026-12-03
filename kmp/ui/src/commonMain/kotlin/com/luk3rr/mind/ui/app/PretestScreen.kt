/*
 * Filename: PretestScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.clock.localClock
import com.luk3rr.mind.core.contract.PretestRoundInfo
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import kotlinx.coroutines.launch

private const val DEFAULT_COUNT = "5"
private const val COUNT_FIELD_LENGTH = 2

/** The pre-test of a material: choose how many questions, answer them, see the score and the older rounds. */
@Composable
fun PretestScreen(model: PretestModel, title: String, tzOffset: (Long) -> Int, canWrite: Boolean, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            when (model.stage) {
                is PretestStage.Summary -> "Resumo do pré-teste"
                is PretestStage.History -> "Histórico de pré-testes: $title"
                else -> "Pré-teste: $title"
            },
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
        when (val stage = model.stage) {
            PretestStage.Choosing -> Choosing(model, canWrite, onBack)
            is PretestStage.Answering -> Answering(model, stage, canWrite)
            is PretestStage.Summary -> Summary(model, stage, onBack)
            is PretestStage.History -> History(model, stage.rounds, tzOffset)
        }
    }
}

@Composable
private fun Choosing(model: PretestModel, canWrite: Boolean, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var count by remember { mutableStateOf(DEFAULT_COUNT) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Responda questões deste material antes de estudá-lo. O gabarito aparece só no fim, e a rodada não " +
                    "conta nas estatísticas.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Só entram questões aprovadas que você ainda não respondeu na prática.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                count,
                { count = it.filter(Char::isDigit).take(COUNT_FIELD_LENGTH) },
                label = { Text("Quantas questões? (1 a 20)") },
                singleLine = true,
                modifier = Modifier.testTag("pretest-count"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    { scope.launch { model.start(count.toIntOrNull()) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("pretest-start"),
                    enabled = canWrite,
                ) { Text("Começar") }
                OutlinedButton(
                    { scope.launch { model.history() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("pretest-history"),
                ) { Text("Histórico de pré-testes") }
                OutlinedButton(onBack, Modifier.heightIn(min = TOUCH_TARGET).testTag("pretest-back")) {
                    Text("Voltar")
                }
            }
        }
    }
}

@Composable
private fun Answering(model: PretestModel, stage: PretestStage.Answering, canWrite: Boolean) {
    val scope = rememberCoroutineScope()
    val question = stage.questions[stage.position]
    Notice(
        "Você ainda não estudou este material, então errar aqui é esperado. Esta rodada não conta nas estatísticas " +
            "nem no caderno de erros.",
        MaterialTheme.colorScheme.tertiary,
    )
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Questão ${stage.position + 1} de ${stage.questions.size}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("position"),
            )
            QuestionBody(question, model.chosen[question.id], enabled = question.id !in model.answered) {
                model.choose(question.id, it)
            }
            if (question.id in model.answered) {
                Text("Você já respondeu esta questão; o gabarito aparece no resumo.")
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    { model.previous() },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("previous"),
                    enabled = stage.position > 0,
                ) { Text("Anterior") }
                OutlinedButton(
                    { scope.launch { model.forward() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("skip"),
                ) { Text("Pular") }
                Button(
                    { scope.launch { model.answer() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("answer"),
                    enabled = canWrite && question.id !in model.answered && model.chosen[question.id] != null,
                ) { Text("Responder") }
                OutlinedButton(
                    { scope.launch { model.finish() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("finish"),
                ) { Text("Encerrar") }
            }
        }
    }
}

@Composable
private fun Summary(model: PretestModel, stage: PretestStage.Summary, onBack: () -> Unit) {
    val summary = stage.summary
    Text(
        "Fora das estatísticas: estas respostas não contam como prática.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        "${summary.correct} de ${summary.total} certas",
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.testTag("score"),
    )
    FeedbackList(summary.entries)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ model.again() }, Modifier.heightIn(min = TOUCH_TARGET).testTag("pretest-again")) {
            Text("Nova rodada")
        }
        OutlinedButton(onBack, Modifier.heightIn(min = TOUCH_TARGET).testTag("summary-back")) {
            Text("Voltar a Estatísticas")
        }
    }
}

@Composable
private fun History(model: PretestModel, rounds: List<PretestRoundInfo>, tzOffset: (Long) -> Int) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (rounds.isEmpty()) {
                Text(
                    "Você ainda não fez nenhum pré-teste deste material.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("history-empty"),
                )
            }
            rounds.forEach { round ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${round.answeredAt.take(DATE_LENGTH)} ${localClock(round.answeredAt, tzOffset)} · " +
                            "${round.correct} de ${round.total}",
                        Modifier.weight(1f),
                    )
                    OutlinedButton(
                        { scope.launch { model.showSummary(round.roundId) } },
                        Modifier.heightIn(min = TOUCH_TARGET),
                    ) { Text("Ver gabarito") }
                }
            }
        }
    }
    OutlinedButton({ model.again() }, Modifier.heightIn(min = TOUCH_TARGET).testTag("history-back")) {
        Text("Voltar aos pré-testes")
    }
}

private const val DATE_LENGTH = 10
