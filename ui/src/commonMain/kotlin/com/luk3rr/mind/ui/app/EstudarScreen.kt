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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.TodayStudy
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.ui.CardMarkdown
import com.luk3rr.mind.ui.controls.BackLink
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.HelpGroup
import com.luk3rr.mind.ui.controls.HelpHint
import com.luk3rr.mind.ui.controls.OutlinedButton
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
    newItem: (@Composable () -> Unit)? = null,
    created: String? = null,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var settings: TodayStudy? by remember { mutableStateOf(null) }
    fun openSettings() {
        scope.launch { settings = model.settings() }
    }
    val revision = LocalDataRevision.current
    LaunchedEffect(model) { focus.requestFocus() }
    // Also when another device changed something: the card being answered stays, what waits is read again.
    LaunchedEffect(model, revision, created) { model.open() }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .testTag(STUDY_SCREEN_TAG).focusRequester(focus).focusable().onPreviewKeyEvent { event ->
                handleKey(event, model, scope)
            },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (model.state is StudyState.Empty) BackLink("Hoje", "study-back", onBack = onBack)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Cards",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.testTag(SCREEN_TITLE_TAG),
            )
            model.counts?.let { Text("${it.toStudy} restantes", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            OutlinedButton(onClick = ::openSettings) { Text("Ajustes") }
            newItem?.invoke()
        }
        model.queue.facets?.let { facets ->
            QueueFilterRow(
                facets,
                model.queue.filter,
                model.queue.mix,
                onFilter = { scope.launch { model.change { choose(it) } } },
                onMix = { scope.launch { model.change { choose(it) } } },
            )
        }
        model.saveError?.let { SaveError(it) { scope.launch { model.retry() } } }
        when (val state = model.state) {
            StudyState.Loading -> Text("Carregando…", color = MaterialTheme.colorScheme.onSurfaceVariant)

            is StudyState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)

            // One place in the screen for both sides of a card, or the card could not turn from one to the other.
            is StudyState.Question, is StudyState.Answer -> {
                val revealed = state is StudyState.Answer
                val card = (state as? StudyState.Answer)?.card ?: (state as StudyState.Question).card
                Card(card, model, revealed, keyboardHints, scope)
                if (revealed && canWrite) {
                    ItemActions(model.fix, card.itemId, { model.next(it.id) }, { model.next() })
                }
            }

            is StudyState.Empty -> StudyDone(state, model, tzOffset, ::openSettings)
        }
    }
    settings?.let { today ->
        StudySettingsDialog(today, onClose = { settings = null }, onSave = model::saveSettings) {
            scope.launch { model.next() }
        }
    }
}

private val STUDY_KEYS = listOf(
    HelpGroup(
        "Estudar",
        listOf(
            "Espaço" to "mostrar a resposta",
            "1 a 4" to "avaliar: Errei, Difícil, Bom, Fácil",
            "Ctrl+Z" to "desfazer a última avaliação",
        ),
    ),
)

private fun handleKey(
    event: androidx.compose.ui.input.key.KeyEvent,
    model: StudyRunModel,
    scope: kotlinx.coroutines.CoroutineScope,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if (event.isCtrlPressed || event.isMetaPressed) return handleUndo(event.key, model, scope)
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

/** Ctrl+Z (or Command+Z) takes back the last rating; no other combination is a shortcut here. */
private fun handleUndo(key: Key, model: StudyRunModel, scope: kotlinx.coroutines.CoroutineScope): Boolean {
    val undo = key == Key.Z
    if (undo) scope.launch { model.undo() }
    return undo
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

/** The question side. */
@Composable
private fun CardFront(heading: String?, card: CardView) {
    heading?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    CardMarkdown(card.front.joinToString("") { it.text })
    Pictures(card.images, "front")
}

/** The answer side, with the question again, quieter, so it can be checked against the answer. */
@Composable
private fun CardBack(heading: String?, card: CardView) {
    heading?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    val colors = MaterialTheme.colorScheme
    MaterialTheme(colorScheme = colors.copy(onSurface = colors.onSurfaceVariant)) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
            CardMarkdown(card.front.joinToString("") { it.text })
        }
    }
    Pictures(card.images, "front")
    androidx.compose.material3.HorizontalDivider()
    CardMarkdown(card.back.joinToString("") { it.text })
    Pictures(card.images, "back")
    CardSource(card)
}

@Composable
private fun Card(
    card: CardView,
    model: StudyRunModel,
    revealed: Boolean,
    keyboardHints: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    val heading =
        model.counts?.let { counts ->
            listOfNotNull(
                "${counts.newAvailable} novos · ${counts.learning} aprendendo · ${counts.review} revisões",
                "Novo".takeIf { card.isNew },
                card.topic,
            ).joinToString(" · ")
        }
    val animated = LocalAppearance.current?.cardAnimations != false
    SlidingIn(model.turn, animated) {
        FlippingCard(
            revealed,
            animated,
            front = { CardFront(heading, card) },
            back = { CardBack(heading, card) },
        )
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
                        Text(withKey(label, rating.value.toString(), keyboardHints))
                        Text(interval(card, rating), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    } else {
        Button(onClick = {
            scope.launch { model.reveal() }
        }, modifier = Modifier.testTag("reveal")) { Text(withKey("Mostrar resposta", "Espaço", keyboardHints)) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = {
            scope.launch { model.undo() }
        }, enabled = model.rated > 0, modifier = Modifier.testTag("undo")) {
            Text(withKey("Desfazer", "Ctrl+Z", keyboardHints))
        }
        if (keyboardHints) HelpHint("Atalhos do estudo", STUDY_KEYS, Modifier.testTag("keyboard-hint"))
    }
}

private fun interval(card: CardView, rating: Rating): String = when (rating) {
    Rating.AGAIN -> card.previews.again
    Rating.HARD -> card.previews.hard
    Rating.GOOD -> card.previews.good
    Rating.EASY -> card.previews.easy
}
