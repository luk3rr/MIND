/*
 * Filename: SelectionGenerationDialog.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val SHOWN_LINES = 3
private const val QUANTITY_DIGITS = 2

private val QUESTION_CHOICES = listOf(
    "certo_errado" to "Certo ou errado",
    "multiple_choice_4" to "Múltipla escolha (4 alternativas)",
    "multiple_choice_5" to "Múltipla escolha (5 alternativas)",
)

@Composable
private fun Chip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    FilterChip(selected, onClick, { Text(label) }, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag))
}

@Composable
private fun Choices(model: SelectionGeneration) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Cards", model.kind == "card", "gen-kind-card") { model.chooseKind("card") }
        Chip("Questões", model.kind == "question", "gen-kind-question") { model.chooseKind("question") }
    }
    Text("Tipo (opcional)", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("O modelo escolhe", model.subtype == null, "gen-type-auto") { model.subtype = null }
        (if (model.kind == "card") CARD_TYPES.toList() else QUESTION_CHOICES).forEach { (value, label) ->
            Chip(label, model.subtype == value, "gen-type-$value") { model.subtype = value }
        }
    }
}

@Composable
private fun Fields(model: SelectionGeneration) {
    OutlinedTextField(
        model.quantity,
        { model.quantity = it.filter(Char::isDigit).take(QUANTITY_DIGITS) },
        Modifier.fillMaxWidth().testTag("gen-quantity"),
        label = { Text("Quantidade (opcional)") },
        placeholder = { Text("1 a 20; vazio = o modelo decide") },
        isError = model.badQuantity,
        supportingText = if (model.badQuantity) {
            { Text("Peça de 1 a 20 itens.") }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
    )
    OutlinedTextField(
        model.subject,
        { model.subject = it },
        Modifier.fillMaxWidth().testTag("gen-subject"),
        label = { Text("Assunto (opcional)") },
        placeholder = { Text("Vazio = o modelo escolhe os assuntos") },
        singleLine = true,
    )
    OutlinedTextField(
        model.instructions,
        { model.instructions = it },
        Modifier.fillMaxWidth().testTag("gen-instructions"),
        label = { Text("O que você quer especificamente (opcional)") },
    )
}

@Composable
private fun Draft(model: SelectionGeneration, row: DraftRow, scope: CoroutineScope, onEdit: (DraftRow) -> Unit) {
    val draft = row.suggestion.draft
    Card(Modifier.fillMaxWidth().testTag("gen-row-${row.id}")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            row.suggestion.topic?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
            Text(titleOf(draft))
            Text(
                when (draft) {
                    is CardDraft -> draft.back
                    is QuestionDraft -> "Resposta: ${draft.answer}. ${draft.explanation}"
                },
                style = MaterialTheme.typography.bodySmall,
            )
            row.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (row.saved) {
                Text(if (row.linked) "Salvo e aprovado" else "Salvo e aprovado (sem o atalho Ver no PDF)")
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ scope.launch { model.save(row) } }, Modifier.testTag("gen-save-${row.id}")) {
                        Text("Salvar")
                    }
                    TextButton({ onEdit(row) }, Modifier.testTag("gen-edit-${row.id}")) { Text("Editar") }
                    TextButton({ model.discard(row) }, Modifier.testTag("gen-discard-${row.id}")) {
                        Text("Descartar")
                    }
                }
            }
        }
    }
}

@Composable
private fun Outcome(model: SelectionGeneration, scope: CoroutineScope, onEdit: (DraftRow) -> Unit) {
    if (model.waiting) Text("Pedindo ao modelo…")
    model.problem?.let { Text(it, Modifier.testTag("gen-problem"), color = MaterialTheme.colorScheme.error) }
    if (model.rows.isNotEmpty()) {
        Text(
            "${countText(model.rows.size, "rascunho", "rascunhos")} do trecho",
            style = MaterialTheme.typography.titleMedium,
        )
    } else if (model.asked && !model.waiting && model.problem == null) {
        Text("Nenhum item gerado para este pedido.", Modifier.testTag("gen-none"))
    }
    model.rows.forEach { Draft(model, it, scope, onEdit) }
    if (model.discarded > 0) {
        Text(
            countText(model.discarded, "item descartado", "itens descartados") +
                ": citação fora do trecho, texto inválido ou repetido.",
            Modifier.testTag("gen-discarded"),
        )
    }
    if (model.rows.any { !it.saved }) Text("Fechar descarta os rascunhos que você não salvou.")
}

/**
 * The request for items from a marked passage and the drafts that came back. [scope] outlives the dialog, which
 * leaves the screen while a draft is edited.
 */
@Composable
internal fun SelectionGenerationDialog(
    model: SelectionGeneration,
    scope: CoroutineScope,
    onEdit: (DraftRow) -> Unit,
    onClose: () -> Unit,
) {
    LaunchedEffect(model, model.kind, model.subtype, model.quantity) { model.refreshEstimate() }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Gerar itens do trecho") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Text(
                    "Trecho · ${passagePages(
                        model.page,
                        model.lastPage,
                    )} · ${model.passage.length} de $MAX_PASSAGE caracteres",
                    style = MaterialTheme.typography.labelMedium,
                )
                Text("“${model.passage}”", maxLines = SHOWN_LINES, overflow = TextOverflow.Ellipsis)
                if (model.tooLong) {
                    Text(
                        "Trecho com mais de 8.000 caracteres: selecione um trecho menor.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Choices(model)
                Fields(model)
                model.estimate?.let { Text(it, Modifier.testTag("gen-estimate")) }
                Outcome(model, scope, onEdit)
            }
        },
        confirmButton = {
            Button(
                { scope.launch { model.generate() } },
                Modifier.testTag("gen-start"),
                enabled = !model.waiting && !model.tooLong && !model.badQuantity,
            ) { Text(if (model.asked) "Pedir mais" else "Gerar") }
        },
        dismissButton = { TextButton(onClose, Modifier.testTag("gen-close")) { Text("Fechar") } },
    )
}

/** "p. 12" for one page and "p. 12 a 13" for a passage that goes over a page break. */
internal fun passagePages(first: Int, last: Int) = if (last > first) "p. $first a $last" else "p. $first"
