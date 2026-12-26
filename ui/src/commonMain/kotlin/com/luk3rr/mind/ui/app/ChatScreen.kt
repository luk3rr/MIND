/*
 * Filename: ChatScreen.kt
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.ChatReply
import com.luk3rr.mind.core.contract.CitationInfo
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Asks the material: answers only from the excerpts found, with verified citations. [scope] outlives the screen, so an
 * answer that is on its way is not lost when the person looks at another section.
 */
@Composable
fun ChatScreen(model: ChatModel, canWrite: Boolean, scope: CoroutineScope, onSource: (CitationInfo) -> Unit) {
    LaunchedEffect(model, LocalDataRevision.current) { model.load() }
    var confirming by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Chat com a base",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        Text(
            "Responde só com o que está nos seus materiais e cita a fonte.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        QuestionCard(model, canWrite, scope)
        if (model.loaded && model.messages.isEmpty()) {
            Text("Nenhuma pergunta ainda.", Modifier.testTag("chat-empty"))
        }
        model.messages.forEach { Message(it, onSource) }
        if (model.messages.isNotEmpty()) {
            DangerButton(
                { confirming = true },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("chat-clear"),
                enabled = canWrite,
            ) { Text("Limpar histórico") }
        }
    }
    if (confirming) {
        ClearDialog(onClose = { confirming = false }) {
            confirming = false
            scope.launch { model.clear() }
        }
    }
}

@Composable
private fun QuestionCard(model: ChatModel, canWrite: Boolean, scope: CoroutineScope) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                model.question,
                model::type,
                Modifier.fillMaxWidth().testTag("chat-question"),
                label = { Text("Sua pergunta") },
                minLines = 3,
                isError = model.error != null,
            )
            model.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("chat-error"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    { scope.launch { model.ask() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("chat-ask"),
                    enabled = canWrite && model.canAsk,
                ) { Text("Perguntar") }
                if (model.asking) Text("Procurando nos materiais…", Modifier.testTag("chat-asking"))
            }
        }
    }
}

@Composable
private fun Message(reply: ChatReply, onSource: (CitationInfo) -> Unit) {
    Card(Modifier.fillMaxWidth().testTag("chat-message-${reply.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(reply.question, style = MaterialTheme.typography.titleMedium)
            if (reply.supported) {
                Text(reply.answer)
            } else {
                Notice("Sem suporte no material. ${reply.answer}", MaterialTheme.colorScheme.error)
            }
            if (reply.citations.isNotEmpty()) {
                Text("Fontes", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            reply.citations.forEachIndexed { index, citation ->
                Text("“${citation.quote}”", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton({ onSource(citation) }, Modifier.testTag("chat-source-${reply.id}-$index")) {
                    Text(
                        "Abrir trecho: ${citation.materialTitle}" + citation.page?.let { ", página $it" }.orEmpty(),
                    )
                }
                // Only PDF files have pages, so a page is enough to know there is one to see.
                SeeInPdf(
                    citation.page?.let { ReaderTarget(citation.materialId, it, citation.quote) },
                    "see-pdf-chat-${reply.id}-$index",
                )
            }
        }
    }
}

@Composable
private fun ClearDialog(onClose: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Limpar o histórico do chat") },
        text = { Text("As perguntas e respostas deste workspace serão apagadas.") },
        confirmButton = {
            DangerButton(onConfirm, Modifier.testTag("chat-clear-confirm"), confirm = true) { Text("Limpar histórico") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}
