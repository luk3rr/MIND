/*
 * Filename: PraticarScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.HelpGroup
import com.luk3rr.mind.ui.controls.HelpHint
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

const val PRACTICE_SCREEN_TAG: String = "practice-screen"

private val OPTION_KEYS = mapOf(Key.A to "A", Key.B to "B", Key.C to "C", Key.D to "D", Key.E to "E")
private val CONFIDENCE_KEYS = mapOf(Key.One to 1, Key.Two to 2, Key.Three to 3)

/** The Practice screen: one question at a time, with the correction when the workspace shows it. */
@Composable
fun PraticarScreen(
    model: PraticarModel,
    keyboardHints: Boolean,
    canWrite: Boolean,
    newItem: (@Composable () -> Unit)? = null,
    created: String? = null,
    onPending: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var showSettings by remember { mutableStateOf(false) }
    LaunchedEffect(model) {
        if (!model.loaded) model.start()
        focus.requestFocus()
    }
    LaunchedEffect(model, created) { if (created != null) model.itemAdded() }
    val scroll = rememberScrollState()
    val controls = rememberStudyControls()
    val entry = model.entry.takeIf { model.loaded && model.block == null }
    val presence = Modifier.studyPresence(model, model::touched, model::leave)
    StudyScaffold(
        scroll,
        Modifier.fillMaxWidth().then(presence).testTag(PRACTICE_SCREEN_TAG).focusRequester(focus).focusable()
            .onPreviewKeyEvent { keyPressed(it, model, keyboardHints, scope) },
        actions = entry?.let { shown -> { Buttons(model, shown, keyboardHints, canWrite, scope) } },
    ) {
        Header(model, controls, onSettings = { showSettings = true }, onPending = onPending, newItem, scope)
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
        if (!canWrite) {
            Notice(
                "Somente leitura: as respostas não são gravadas nesta pasta.",
                MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val shown = if (model.block != null) "block" else entry?.question?.item?.id
        StudyItem(scroll, shown) { Body(model, keyboardHints, canWrite, scope) }
    }
    val current = model.settings
    if (showSettings && current != null) {
        PracticeSettingsDialog(current, canWrite, onSave = model::saveSettings) { showSettings = false }
    }
}

@Composable
private fun Header(
    model: PraticarModel,
    controls: StudyControls,
    onSettings: () -> Unit,
    onPending: () -> Unit,
    newItem: (@Composable () -> Unit)?,
    scope: CoroutineScope,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Questões",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        newItem?.invoke()
        StudyControlsToggle(controls)
    }
    if (!controls.open) {
        model.facets?.let {
            val redo = if (model.redo) " · refazendo certas" else ""
            Text(
                queueSummary(it, model.filter, model.mixChoice) + redo,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("study-summary"),
            )
        }
        return
    }
    model.counts?.let {
        Text(
            "${it.unseen} novas · ${it.retry} para refazer · " +
                "hoje: ${it.answeredToday} respostas, ${it.correctToday} certas",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("practice-counts"),
        )
    }
    model.facets?.let { facets ->
        QueueFilterRow(
            facets,
            model.filter,
            model.mixChoice,
            onFilter = { scope.launch { model.setFilter(it) } },
            onMix = { scope.launch { model.setMix(it) } },
        )
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(model.redo, { scope.launch { model.toggleRedo() } }, Modifier.testTag("redo"))
            Text("Refazer certas")
        }
        OutlinedButton(onSettings, Modifier.heightIn(min = TOUCH_TARGET).testTag("practice-settings")) {
            Text("Ajustes das práticas")
        }
        OutlinedButton(onPending, Modifier.heightIn(min = TOUCH_TARGET).testTag("open-pending")) {
            Text("Feedback pendente")
        }
    }
}

@Composable
private fun Body(model: PraticarModel, keyboardHints: Boolean, canWrite: Boolean, scope: CoroutineScope) {
    val block = model.block
    val entry = model.entry
    when {
        !model.loaded -> Text("Carregando…", color = MaterialTheme.colorScheme.onSurfaceVariant)

        block != null ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Fim do bloco",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.testTag("block-title"),
                )
                Text(
                    "Você respondeu ${block.size} ${if (block.size == 1) "questão" else "questões"}. " +
                        "Veja o gabarito e os comentários.",
                )
                FeedbackList(block)
                Button(
                    { scope.launch { model.newBlock() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("new-block"),
                ) { Text("Continuar praticando") }
            }

        entry == null -> EndOfQueue(model, scope)

        else -> QuestionPanel(model, entry, keyboardHints, canWrite, scope)
    }
}

@Composable
private fun EndOfQueue(model: PraticarModel, scope: CoroutineScope) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (model.deck.isEmpty()) {
                    "Nenhuma questão para praticar agora."
                } else {
                    "Você chegou ao fim da fila de questões."
                },
                modifier = Modifier.testTag("practice-empty"),
            )
            if (model.skipped > 0) {
                OutlinedButton(
                    { model.backToSkipped() },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("back-to-skipped"),
                ) { Text("Voltar às puladas (${model.skipped})") }
            }
            if (model.waiting.isNotEmpty()) {
                Button({ scope.launch { model.releaseBlock() } }, Modifier.heightIn(min = TOUCH_TARGET)) {
                    Text("Ver o feedback agora")
                }
            }
        }
    }
}

@Composable
private fun QuestionPanel(
    model: PraticarModel,
    entry: DeckEntry,
    keyboardHints: Boolean,
    canWrite: Boolean,
    scope: CoroutineScope,
) {
    val given = entry.given
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Questão ${model.index + 1} de ${model.deck.size}" +
                    (entry.question.item.topic?.let { " · $it" } ?: "") + " · " + entry.question.item.subtype,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("position"),
            )
            val feedback = entry.feedback
            if (given != null && feedback != null) {
                FeedbackCard(feedback)
                if (!feedback.correct && canWrite) MakeCardRow(entry) { scope.launch { model.makeCard() } }
            } else {
                val shown = entry.chosen ?: given?.answer
                QuestionBody(entry.question.item, shown, enabled = given == null) { model.choose(it) }
            }
            if (given == null && model.askConfidence) {
                ConfidencePicker(entry.confidence, enabled = canWrite, keyboardHints) { model.setConfidence(it) }
                if (model.needsConfidence) {
                    Text("Informe o quanto você está seguro.", color = MaterialTheme.colorScheme.error)
                }
            }
            if (given != null && feedback == null) {
                Notice(
                    "Resposta registrada. O gabarito e o comentário aparecem ao fim do bloco.",
                    MaterialTheme.colorScheme.tertiary,
                )
            }
            if (canWrite) QuestionActions(model, entry)
        }
    }
}

/** After a wrong answer: make a card out of the mistake, once; the result is told under the button. */
@Composable
private fun MakeCardRow(entry: DeckEntry, onMake: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onMake,
            Modifier.heightIn(min = TOUCH_TARGET).testTag("make-card"),
            enabled =
            entry.cardMessage == null,
        ) {
            Text("Virar card")
        }
        entry.cardMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("card-message"))
        }
    }
}

@Composable
private fun Buttons(
    model: PraticarModel,
    entry: DeckEntry,
    keyboardHints: Boolean,
    canWrite: Boolean,
    scope: CoroutineScope,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            { model.previous() },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("previous"),
            enabled = model.index > 0,
        ) { Text(withKey("Anterior", "←", keyboardHints)) }
        if (entry.given == null) {
            OutlinedButton(
                { scope.launch { model.forward() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("skip"),
            ) { Text(withKey("Pular", "→", keyboardHints)) }
            Button(
                { scope.launch { model.submit() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("answer"),
                enabled = canWrite && entry.chosen != null,
            ) { Text(withKey("Responder", "Enter", keyboardHints)) }
        } else {
            Button(
                { scope.launch { model.forward() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("next"),
            ) { Text(withKey("Próxima", "Enter", keyboardHints)) }
            if (entry.feedback == null) {
                OutlinedButton(
                    { scope.launch { model.releaseBlock() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("see-feedback"),
                ) { Text("Ver o feedback agora") }
            }
        }
        if (keyboardHints) HelpHint("Atalhos das questões", PRACTICE_KEYS, Modifier.testTag("keyboard-hint"))
    }
}

private val PRACTICE_KEYS = listOf(
    HelpGroup(
        "Questões",
        listOf(
            "A a E" to "escolher a alternativa",
            "1 a 3" to "informar a confiança",
            "Enter" to "responder e, depois, seguir",
            "← →" to "questão anterior e seguinte",
        ),
    ),
)

private suspend fun enter(model: PraticarModel, entry: DeckEntry) {
    if (entry.given == null) model.submit() else model.forward()
}

private fun keyPressed(event: KeyEvent, model: PraticarModel, keyboardHints: Boolean, scope: CoroutineScope): Boolean {
    if (!keyboardHints || event.type != KeyEventType.KeyDown || model.block != null) return false
    val entry = model.entry ?: return false
    return choiceKey(event.key, model, entry) || navigationKey(event.key, model, entry, scope)
}

/** A to E choose an option and 1 to 3 the confidence. */
private fun choiceKey(key: Key, model: PraticarModel, entry: DeckEntry): Boolean {
    val option = OPTION_KEYS[key]?.takeIf { letter -> entry.question.item.options.any { it.key == letter } }
    val level = CONFIDENCE_KEYS[key]?.takeIf { model.askConfidence }
    return when {
        option != null -> true.also { model.choose(option) }
        level != null -> true.also { model.setConfidence(level) }
        else -> false
    }
}

/** Enter answers or goes on, and the arrows go forward and back. */
private fun navigationKey(key: Key, model: PraticarModel, entry: DeckEntry, scope: CoroutineScope): Boolean =
    when (key) {
        Key.Enter -> true.also { scope.launch { enter(model, entry) } }
        Key.DirectionRight -> true.also { scope.launch { model.forward() } }
        Key.DirectionLeft -> true.also { model.previous() }
        else -> false
    }
