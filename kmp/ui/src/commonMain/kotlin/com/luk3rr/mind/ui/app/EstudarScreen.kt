/*
 * Filename: EstudarScreen.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.clock.localClock
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.StudySettingsInfo
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.ui.CardMarkdown
import com.luk3rr.mind.ui.theme.RatingColors
import kotlinx.coroutines.launch

/** Test tag of the Study screen, the one that listens to the keyboard shortcuts. */
const val STUDY_SCREEN_TAG: String = "study-screen"

private val NOTES =
    listOf(
        Triple(Rating.AGAIN, "Errei", RatingColors.again),
        Triple(Rating.HARD, "Difícil", RatingColors.hard),
        Triple(Rating.GOOD, "Bom", RatingColors.good),
        Triple(Rating.EASY, "Fácil", RatingColors.easy),
    )

/** The Study screen: one card at a time, the answer on request, and four notes with their next interval. */
@Composable
fun EstudarScreen(
    model: StudyRunModel,
    tzOffset: (Long) -> Int,
    keyboardHints: Boolean,
    canWrite: Boolean = true,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var settings: StudySettingsInfo? by remember { mutableStateOf(null) }
    var showSettings by remember { mutableStateOf(false) }
    LaunchedEffect(model) {
        if (model.state == StudyState.Loading) model.next()
        focus.requestFocus()
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .testTag(STUDY_SCREEN_TAG).focusRequester(focus).focusable().onPreviewKeyEvent { event ->
                handleKey(event, model, scope)
            },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Estudar",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.testTag(SCREEN_TITLE_TAG),
            )
            model.counts?.let { Text("${it.toStudy} restantes", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            OutlinedButton(onClick = {
                scope.launch {
                    settings = model.settings()
                    showSettings = true
                }
            }) { Text("Ajustes") }
        }
        model.saveError?.let { SaveError(it) { scope.launch { model.retry() } } }
        when (val state = model.state) {
            StudyState.Loading -> Text("Carregando…", color = MaterialTheme.colorScheme.onSurfaceVariant)

            is StudyState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)

            is StudyState.Question -> Card(state.card, model, revealed = false, keyboardHints, scope)

            is StudyState.Answer -> {
                Card(state.card, model, revealed = true, keyboardHints, scope)
                if (canWrite) {
                    ItemActions(model.fix, state.card.itemId, { model.next(it.id) }, { model.next() })
                }
            }

            is StudyState.Empty -> Empty(state, model, tzOffset, onBack, scope)
        }
    }
    val current = settings
    if (showSettings && current != null) {
        SettingsDialog(current, onClose = { showSettings = false }, onSave = model::saveSettings)
    }
}

private fun handleKey(
    event: androidx.compose.ui.input.key.KeyEvent,
    model: StudyRunModel,
    scope: kotlinx.coroutines.CoroutineScope,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val rating =
        when (event.key) {
            Key.One -> Rating.AGAIN
            Key.Two -> Rating.HARD
            Key.Three -> Rating.GOOD
            Key.Four -> Rating.EASY
            else -> null
        }
    return when {
        event.key == Key.Spacebar -> true.also { scope.launch { model.reveal() } }
        rating != null -> true.also { scope.launch { model.rate(rating) } }
        else -> false
    }
}

@Composable
private fun SaveError(message: String, onRetry: () -> Unit) {
    val color = MaterialTheme.colorScheme.error
    Row(
        Modifier.fillMaxWidth().border(1.dp, color, RoundedCornerShape(8.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Não foi possível gravar a revisão. Nada foi alterado; o card continua na tela. $message",
            Modifier.weight(1f),
            color = color,
        )
        OutlinedButton(onClick = onRetry, modifier = Modifier.testTag("retry")) { Text("Tentar de novo") }
    }
}

/** Where the card came from, and the way to check it in the PDF. */
@Composable
private fun CardSource(card: CardView) {
    if (card.sourceTitle.isBlank()) return
    Text(
        "Fonte: ${card.sourceTitle}" + card.sourcePage?.let { " · página $it" }.orEmpty(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SeeInPdf(pdfTarget(card.pdfSource), "see-pdf-card")
}

@Composable
private fun Card(
    card: CardView,
    model: StudyRunModel,
    revealed: Boolean,
    keyboardHints: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    val counts = model.counts
    androidx.compose.material3.Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (counts != null) {
                Text(
                    "${counts.newAvailable} novos · ${counts.learning} aprendendo · ${counts.review} revisões",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            CardMarkdown(card.front.joinToString("") { it.text })
            Pictures(card.images, "front")
            if (revealed) {
                androidx.compose.material3.HorizontalDivider()
                CardMarkdown(card.back.joinToString("") { it.text })
                Pictures(card.images, "back")
                CardSource(card)
            }
        }
    }
    if (revealed) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NOTES.forEach { (rating, label, color) ->
                Button(
                    onClick = { scope.launch { model.rate(rating) } },
                    modifier = Modifier.weight(1f).testTag("rate-${rating.value}"),
                    colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = RatingColors.onRating),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(label)
                        Text(interval(card, rating), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    } else {
        Button(onClick = {
            scope.launch { model.reveal() }
        }, modifier = Modifier.testTag("reveal")) { Text("Mostrar resposta") }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = {
            scope.launch { model.undo() }
        }, enabled = model.rated > 0, modifier = Modifier.testTag("undo")) {
            Text("Desfazer")
        }
        if (keyboardHints) {
            Text("Espaço mostra a resposta; 1 a 4 avaliam", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun interval(card: CardView, rating: Rating): String = when (rating) {
    Rating.AGAIN -> card.previews.again
    Rating.HARD -> card.previews.hard
    Rating.GOOD -> card.previews.good
    Rating.EASY -> card.previews.easy
}

@Composable
private fun Empty(
    state: StudyState.Empty,
    model: StudyRunModel,
    tzOffset: (Long) -> Int,
    onBack: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    androidx.compose.material3.Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val title =
                when {
                    state.studied > 0 -> "Sessão concluída: ${state.studied} cards em ${state.minutes} min."

                    state.waiting != null -> "Fila vazia. O próximo card volta às ${localClock(
                        state.waiting.due,
                        tzOffset,
                    )}."

                    else -> "Fila vazia."
                }
            Text(title, modifier = Modifier.testTag("empty-title"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onBack) { Text("Voltar a Hoje") }
                OutlinedButton(onClick = {
                    scope.launch { model.studyMore() }
                }, modifier = Modifier.testTag("more-new")) {
                    Text("Estudar mais 10 novos")
                }
            }
        }
    }
}

/** The settings of the study; the dialog stays open, with the reason, until what was typed is accepted. */
@Composable
private fun SettingsDialog(
    current: StudySettingsInfo,
    onClose: () -> Unit,
    onSave: suspend (Int?, Int?, Double?, String?) -> String?,
) {
    val scope = rememberCoroutineScope()
    var newPerDay by remember { mutableStateOf(current.newPerDay.toString()) }
    var goal by remember { mutableStateOf(current.dailyGoal.toString()) }
    var retention by remember { mutableStateOf(current.desiredRetention.toString()) }
    var steps by remember { mutableStateOf(current.learningSteps) }
    var problem: String? by remember { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Ajustes de estudo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(newPerDay, { newPerDay = it }, label = { Text("Cards novos por dia") })
                OutlinedTextField(goal, { goal = it }, label = { Text("Meta diária de cards (1 a 2000)") })
                OutlinedTextField(retention, { retention = it }, label = { Text("Retenção desejada") })
                OutlinedTextField(steps, { steps = it }, label = { Text("Passos de aprendizado") })
                problem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("settings-error"))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    scope.launch {
                        val answer = onSave(
                            newPerDay.toIntOrNull(),
                            goal.toIntOrNull(),
                            retention.replace(',', '.').toDoubleOrNull(),
                            steps,
                        )
                        if (answer == null) onClose() else problem = answer
                    }
                },
                modifier = Modifier.testTag("settings-save"),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } },
    )
}
