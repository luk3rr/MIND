/*
 * Filename: GerarScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions") // one small composable per part of the form

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.core.contract.SubjectSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TOUCH_TARGET = 48.dp
private const val ESTIMATE_PAUSE_MS = 300L
private const val RUNS_POLL_MS = 1000L
private const val ANALYSIS_POLL_MS = 1500L
private const val TOPIC_SUGGESTIONS = 6

/** Generate cards or questions from a material (or from the mistakes in a topic) and follow the generations. */
@Composable
fun GerarScreen(model: GerarModel, canWrite: Boolean, onLibrary: () -> Unit, onReview: (RunView) -> Unit) {
    LaunchedEffect(model) { model.load() }
    KeepUpToDate(model, canWrite)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Gerar", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag(SCREEN_TITLE_TAG))
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
        if (model.loaded) {
            if (model.trainTopic == null && model.indexed.isEmpty()) {
                NoMaterial(onLibrary)
            } else {
                GenerationFormCard(model, canWrite)
            }
            RunsList(model, canWrite, onReview)
        }
    }
}

/** The estimate follows the form, the analysis is asked for once, and what is still going is asked about again. */
@Composable
private fun KeepUpToDate(model: GerarModel, canWrite: Boolean) {
    LaunchedEffect(model, model.request) {
        delay(ESTIMATE_PAUSE_MS)
        model.loadEstimate()
    }
    LaunchedEffect(model, model.material?.id, model.trainTopic?.id, canWrite) {
        if (canWrite) model.analyzeIfNeverAnalyzed()
    }
    LaunchedEffect(model, model.running) {
        while (model.running) {
            delay(RUNS_POLL_MS)
            model.loadRuns()
        }
    }
    LaunchedEffect(model, model.analyzing) {
        while (model.analyzing) {
            delay(ANALYSIS_POLL_MS)
            model.loadMaterials()
            if (!model.analyzing) model.loadEstimate()
        }
    }
}

@Composable
private fun NoMaterial(onLibrary: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Importe e aguarde a indexação de um material na Biblioteca.", Modifier.testTag("generate-empty"))
            Button(onLibrary, Modifier.heightIn(min = TOUCH_TARGET).testTag("generate-library")) {
                Text("Biblioteca")
            }
        }
    }
}

@Composable
private fun GenerationFormCard(model: GerarModel, canWrite: Boolean) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            model.formError?.let { Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("generate-error")) }
            if (model.trainTopic == null) SourceFields(model, canWrite) else TrainingBanner(model)
            OutputFields(model)
            if (model.trainTopic == null) TopicNameField(model)
            ExtraFields(model)
            FieldMessage(model, "materialId")
            model.estimate?.let {
                Text(estimateText(it.estimatedUsd), Modifier.testTag("generate-estimate"))
            }
            Button(
                { scope.launch { model.start() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("generate-start"),
                enabled = canWrite && !model.starting,
            ) { Text(if (model.form.kind == GenerationKind.CARDS) "Gerar cards" else "Gerar questões") }
        }
    }
}

internal fun estimateText(usd: Double?): String = usd?.let { "Custo estimado: ~${fineDollars(it)}" }
    ?: "Custo estimado indisponível (atualize o catálogo de modelos em Configurações)."

@Composable
private fun TrainingBanner(model: GerarModel) {
    val topic = model.trainTopic ?: return
    Column(Modifier.testTag("training-banner"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Treino do tópico ${topic.name}", style = MaterialTheme.typography.titleMedium)
        Text("Os itens novos usam os trechos de onde você errou.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        FieldMessage(model, "topicId")
        TextButton(model::stopTraining, Modifier.testTag("training-stop")) { Text("Gerar a partir de um material") }
    }
}

/** The material, what is known about it and the pages to use. */
@Composable
private fun SourceFields(model: GerarModel, canWrite: Boolean) {
    val material = model.material ?: return
    Chooser(
        "generate-material",
        "Material",
        material.title,
        model.indexed.map { entry -> Choice(entry.title) { model.chooseMaterial(entry.id) } },
    )
    SubjectLine(model, material, canWrite)
    if (material.analysis.state != AnalysisState.DONE) {
        Info(
            "Gerando sem a análise do material: os itens usam só a disciplina e a revisão de relevância, sem " +
                "separar texto motivador por trecho. A análise pode terminar depois.",
            "generate-fallback",
        )
    }
    if (model.estimate?.onlyQuestions == true) {
        Info(
            "Este material parece ser só de questões. Serão geradas questões novas inspiradas nelas e cards apenas " +
                "das regras que o gabarito ou o comentário explicam.",
            "generate-only-questions",
        )
    }
    PageFields(model, material.pageCount)
}

@Composable
private fun Info(text: String, tag: String) {
    Notice(text, MaterialTheme.colorScheme.primary, Modifier.testTag(tag))
}

private fun sourceLabel(source: SubjectSource) = when (source) {
    SubjectSource.INFORMED -> "Informada"
    SubjectSource.INFERRED -> "Inferida"
    SubjectSource.TITLE -> "Título"
}

@Composable
private fun SubjectLine(model: GerarModel, material: MaterialView, canWrite: Boolean) {
    var editing by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Disciplina: ${material.subject.value} (${sourceLabel(material.subject.source)}) · " +
                analysisLabel(material),
            Modifier.align(Alignment.CenterVertically).testTag("generate-subject"),
        )
        TextButton({ editing = true }, Modifier.testTag("generate-subject-change"), enabled = canWrite) {
            Text("Alterar")
        }
    }
    if (editing) SubjectDialog(model, material) { editing = false }
}

@Composable
private fun SubjectDialog(model: GerarModel, material: MaterialView, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(material.subject.informed.orEmpty()) }
    var problem: String? by remember { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Disciplina do material") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Deixe vazio para voltar à disciplina que a análise encontrou " +
                        "(${material.subject.inferred ?: "nenhuma"}).",
                )
                OutlinedTextField(
                    text,
                    { text = it },
                    Modifier.fillMaxWidth().testTag("generate-subject-text"),
                    label = { Text("Disciplina") },
                    singleLine = true,
                )
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = model.setSubject(material.id, text)
                        if (problem == null) onClose()
                    }
                },
                Modifier.testTag("generate-subject-confirm"),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

@Composable
private fun PageFields(model: GerarModel, pageCount: Int?) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField(model, "pageFrom", "Da página", model.form.pageFrom, Modifier.weight(1f), model::typePageFrom)
        NumberField(model, "pageTo", "Até a página", model.form.pageTo, Modifier.weight(1f), model::typePageTo)
    }
    Hint(
        "Opcional: deixe em branco para usar o material inteiro. Digite só números" +
            (pageCount?.let { ", de 1 a $it." } ?: "."),
    )
}

@Composable
private fun NumberField(
    model: GerarModel,
    field: String,
    label: String,
    value: String,
    modifier: Modifier,
    onChange: (String) -> Unit,
) {
    Column(modifier) {
        OutlinedTextField(
            value,
            onChange,
            Modifier.fillMaxWidth().testTag("generate-$field"),
            label = { Text(label) },
            singleLine = true,
            isError = field in model.fieldErrors,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        FieldMessage(model, field)
    }
}

/** What to generate, of which type and how many. */
@Composable
private fun OutputFields(model: GerarModel) {
    val form = model.form
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GenerationKind.entries.forEach { kind ->
            FilterChip(
                form.kind == kind,
                { model.chooseKind(kind) },
                { Text(kind.label) },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("generate-kind-${kind.wire}"),
            )
        }
    }
    val cards = form.kind == GenerationKind.CARDS
    val types = if (cards) CARD_TYPES else QUESTION_PROFILES
    Chooser(
        "generate-type",
        if (cards) "Tipo de card" else "Perfil da questão",
        types[form.subtype] ?: form.subtype,
        types.map { (value, label) -> Choice(label) { model.chooseSubtype(value) } },
    )
    NumberField(model, "quantity", "Quantidade", form.quantity, Modifier.fillMaxWidth(), model::typeQuantity)
    Hint("Só números, de 1 a ${form.kind.most}.")
}

/** The topic every item of the run goes to, with the existing ones that match what was typed. */
@Composable
private fun TopicNameField(model: GerarModel) {
    val typed = model.form.topicName
    OutlinedTextField(
        typed,
        model::typeTopicName,
        Modifier.fillMaxWidth().testTag("generate-topic"),
        label = { Text("Tópico (opcional)") },
        placeholder = { Text("Automático: o modelo escolhe") },
        singleLine = true,
    )
    val matches = model.topics
        .filter { typed.isNotBlank() && it.name.contains(typed.trim(), ignoreCase = true) && it.name != typed }
        .take(TOPIC_SUGGESTIONS)
    if (matches.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            matches.forEach { topic ->
                OutlinedButton(
                    { model.typeTopicName(topic.name) },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("generate-topic-${topic.id}"),
                ) { Text(topic.name) }
            }
        }
    }
    Hint(
        "Todos os itens desta geração entram neste tópico. Deixe vazio para o modelo escolher, reaproveitando os " +
            "tópicos que já existem.",
    )
}

/** What the person wants on top of the type. */
@Composable
private fun ExtraFields(model: GerarModel) {
    val form = model.form
    OutlinedTextField(
        form.instructions,
        model::typeInstructions,
        Modifier.fillMaxWidth().testTag("generate-instructions"),
        label = { Text("Instruções para o modelo (opcional)") },
        minLines = 3,
        isError = "instructions" in model.fieldErrors,
    )
    Hint(
        "Peça um foco ou um estilo, por exemplo: \"só questões de aplicação\", \"use números inteiros\" ou " +
            "\"inclua pegadinhas sobre exceções\". A fonte e a citação continuam obrigatórias. " +
            "(${form.instructions.length}/$MAX_INSTRUCTIONS_SHOWN)",
    )
    FieldMessage(model, "instructions")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(form.variations, model::chooseVariations, Modifier.testTag("generate-variations"))
        Text("Criar variações dos itens já aprovados")
    }
    Hint(
        "Os itens aprovados mais recentes deste material ou tópico servem de modelo: o modelo escreve itens novos " +
            "sobre a mesma ideia, com outra forma ou outros dados.",
    )
    FieldMessage(model, "variations")
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun FieldMessage(model: GerarModel, field: String) {
    model.fieldErrors[field]?.let {
        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("generate-error-$field"))
    }
}
