/*
 * Filename: NovoItemDialog.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions") // one small composable per part of the form

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.AssistAction
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import kotlinx.coroutines.launch

private val TOUCH_TARGET = 48.dp
private const val CENT = 0.01

private fun cardSubtypeLabel(subtype: CardSubtype) = when (subtype) {
    CardSubtype.QA -> "Pergunta e resposta"
    CardSubtype.CLOZE -> "Lacuna"
    CardSubtype.COMPARE -> "Comparação"
    CardSubtype.TRUE_FALSE -> "Verdadeiro ou falso"
}

private fun questionSubtypeLabel(subtype: QuestionSubtype) = when (subtype) {
    QuestionSubtype.MULTIPLE_CHOICE -> "Múltipla escolha"
    QuestionSubtype.CERTO_ERRADO -> "Certo ou errado"
}

/** The form to write a card or a question by hand, with an optional source in a material. */
@Composable
internal fun NovoItemDialog(model: NovoItemModel) {
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = model::close,
        title = { Text("Novo item") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) { NovoItemForm(model) }
        },
        confirmButton = {
            Button({ scope.launch { model.save() } }, Modifier.testTag("novo-save")) { Text("Criar item") }
        },
        dismissButton = { TextButton(model::close) { Text("Cancelar") } },
    )
}

/** The fields of the form, without the frame of the dialog. */
@Composable
internal fun NovoItemForm(model: NovoItemModel) {
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KindChips(model)
        if (model.isQuestion) QuestionForm(model) else CardForm(model)
        TextField("Tópico (opcional)", model.topic, "novo-topic", singleLine = true) { model.topic = it }
        AssistForm(model, scope)
        SourceForm(model, scope)
        model.problem?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("novo-error"))
        }
    }
}

@Composable
private fun TextField(
    label: String,
    value: String,
    tag: String,
    singleLine: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        onChange,
        Modifier.fillMaxWidth().testTag(tag),
        label = { Text(label) },
        singleLine = singleLine,
    )
}

@Composable
private fun Chip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    FilterChip(selected, onClick, { Text(label) }, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag))
}

@Composable
private fun KindChips(model: NovoItemModel) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Card", !model.isQuestion, "novo-kind-card") { model.isQuestion = false }
        Chip("Questão", model.isQuestion, "novo-kind-question") { model.isQuestion = true }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (model.isQuestion) {
            QuestionSubtype.entries.forEach {
                Chip(questionSubtypeLabel(it), model.questionSubtype == it, "novo-sub-${it.name.lowercase()}") {
                    model.chooseQuestionSubtype(it)
                }
            }
        } else {
            CardSubtype.entries.forEach {
                Chip(cardSubtypeLabel(it), model.cardSubtype == it, "novo-sub-${it.name.lowercase()}") {
                    model.cardSubtype = it
                }
            }
        }
    }
}

@Composable
private fun CardForm(model: NovoItemModel) {
    PictureEditor(model.images, "front", "frente", {
        TextField("Frente", model.front, "novo-front") { model.front = it }
    }) { model.images = it }
    PictureEditor(model.images, "back", "verso", {
        TextField("Verso", model.back, "novo-back") { model.back = it }
    }) { model.images = it }
}

@Composable
private fun QuestionForm(model: NovoItemModel) {
    PictureEditor(model.images, "statement", "enunciado", {
        TextField("Enunciado", model.statement, "novo-statement") { model.statement = it }
    }) { model.images = it }
    if (model.questionSubtype == QuestionSubtype.MULTIPLE_CHOICE) {
        model.options.forEachIndexed { index, option ->
            PictureEditor(model.images, "option.${option.key}", "alternativa ${option.key}", {
                TextField("Alternativa ${option.key}", option.text, "novo-option-${option.key}") {
                    model.options[index] = option.copy(text = it)
                }
                TextField("Por quê (${option.key})", option.why, "novo-why-${option.key}") {
                    model.options[index] = option.copy(why = it)
                }
            }) { model.images = it }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(model::addOption, Modifier.heightIn(min = TOUCH_TARGET).testTag("novo-add-option")) {
                Text("Mais uma alternativa")
            }
            OutlinedButton(model::removeOption, Modifier.heightIn(min = TOUCH_TARGET).testTag("novo-remove-option")) {
                Text("Menos uma")
            }
        }
    }
    Text("Resposta correta")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val keys = if (model.questionSubtype == QuestionSubtype.CERTO_ERRADO) {
            listOf("C" to "Certo", "E" to "Errado")
        } else {
            model.options.map { it.key to it.key }
        }
        keys.forEach { (key, label) -> Chip(label, model.answer == key, "novo-answer-$key") { model.answer = key } }
    }
    PictureEditor(model.images, "explanation", "explicação", {
        TextField("Explicação", model.explanation, "novo-explanation") { model.explanation = it }
    }) { model.images = it }
}

@Composable
private fun SourceForm(model: NovoItemModel, scope: kotlinx.coroutines.CoroutineScope) {
    var menu by remember { mutableStateOf(false) }
    Text("Fonte (opcional)", style = MaterialTheme.typography.titleSmall)
    OutlinedButton({ menu = true }, Modifier.heightIn(min = TOUCH_TARGET).testTag("novo-material")) {
        Text(model.materials.firstOrNull { it.id == model.materialId }?.title ?: "Sem material")
    }
    DropdownMenu(menu, { menu = false }) {
        DropdownMenuItem({ Text("Sem material") }, {
            model.materialId = null
            menu = false
        })
        model.materials.forEach {
            DropdownMenuItem({ Text(it.title) }, {
                model.materialId = it.id
                menu = false
            }, Modifier.testTag("novo-material-${it.id}"))
        }
    }
    if (model.materialId != null) {
        TextField("Página (vazio se o material não tem páginas)", model.page, "novo-page", singleLine = true) {
            model.page = it
        }
        TextField("Trecho do material", model.quote, "novo-quote") { model.quote = it }
        OutlinedButton(
            { scope.launch { model.check() } },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("novo-check"),
        ) { Text("Conferir trecho") }
        model.match?.let { Text(matchText(it), modifier = Modifier.testTag("novo-match")) }
    }
}

private fun proposalText(item: ItemDraft): String = when (item) {
    is CardDraft -> "Frente: ${item.front}\nVerso: ${item.back}"

    is QuestionDraft -> buildString {
        append("Enunciado: ${item.statement}")
        item.options.forEach { append("\n${it.key}) ${it.text}") }
        append("\nResposta: ${item.answer}\nExplicação: ${item.explanation}")
    }
}

/** "Pedir ajuda ao modelo": the model proposes a new wording; the person decides whether to use it. */
@Composable
private fun AssistForm(model: NovoItemModel, scope: kotlinx.coroutines.CoroutineScope) {
    Text("Ajuda do modelo", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            AssistAction.IMPROVE to "Melhorar",
            AssistAction.FIX to "Corrigir",
            AssistAction.ADJUST to "Ajustar",
        ).forEach { (action, label) ->
            OutlinedButton(
                { scope.launch { model.ask(action) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("novo-assist-${action.name.lowercase()}"),
                enabled = !model.asking,
            ) { Text(label) }
        }
    }
    TextField("O que ajustar (só para \"Ajustar\")", model.instruction, "novo-instruction", singleLine = true) {
        model.instruction = it
    }
    if (model.asking) Text("Pedindo ao modelo…", modifier = Modifier.testTag("novo-asking"))
    model.proposal?.let { item ->
        Text("Proposta do modelo", style = MaterialTheme.typography.titleSmall)
        Text(proposalText(item), modifier = Modifier.testTag("novo-proposal"))
        model.proposalCost?.let {
            Text("Custo da consulta: " + if (it < CENT / 2) "menos de US$ 0,01" else dollars(it))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(model::useProposal, Modifier.heightIn(min = TOUCH_TARGET).testTag("novo-use")) { Text("Usar") }
            OutlinedButton(
                model::discardProposal,
                Modifier.heightIn(min = TOUCH_TARGET).testTag("novo-discard"),
            ) { Text("Descartar") }
        }
    }
}
