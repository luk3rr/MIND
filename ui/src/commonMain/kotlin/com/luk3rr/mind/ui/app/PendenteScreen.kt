/*
 * Filename: PendenteScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import kotlinx.coroutines.launch

/** The feedback that is ready and was not seen: how many answers wait, and the corrections once opened. */
@Composable
fun PendenteScreen(model: PendenteModel, canWrite: Boolean, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(model, LocalDataRevision.current) { model.load() }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "Feedback pendente",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
        when {
            !model.loaded -> Text("Carregando…", color = MaterialTheme.colorScheme.onSurfaceVariant)

            model.count == 0 && model.opened.isEmpty() ->
                Card(Modifier.fillMaxWidth()) {
                    Text(
                        "Você não tem respostas aguardando feedback.",
                        Modifier.padding(24.dp).testTag("pending-empty"),
                    )
                }

            else -> {
                if (model.count > 0) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                pendingText(model.count) + ". O gabarito sai ao fim do bloco ou na virada do dia.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("pending-count"),
                            )
                            Button(
                                { scope.launch { model.open() } },
                                Modifier.heightIn(min = TOUCH_TARGET).testTag("open-feedback"),
                                enabled = canWrite,
                            ) { Text("Ver o feedback agora") }
                        }
                    }
                }
                if (model.opened.isNotEmpty()) {
                    Text("Respostas liberadas", style = MaterialTheme.typography.titleMedium)
                    FeedbackList(model.opened)
                    if (model.remaining > 0) Text("Mais ${model.remaining} respostas")
                }
            }
        }
        OutlinedButton(onBack, Modifier.heightIn(min = TOUCH_TARGET).testTag("pending-back")) { Text("Voltar") }
    }
}

/** "Você tem 1 resposta aguardando", for who waits for the feedback of some answers. */
internal fun pendingText(count: Int) =
    "Você tem " + (if (count == 1) "1 resposta" else "$count respostas") + " aguardando"
