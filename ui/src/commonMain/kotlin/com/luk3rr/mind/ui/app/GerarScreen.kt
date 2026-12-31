/*
 * Filename: GerarScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions") // one small composable per part of the form

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.core.text.fineDollars
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.HelpButton
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.Segmented
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val ESTIMATE_PAUSE_MS = 300L
private const val RUNS_POLL_MS = 1000L
private const val ANALYSIS_POLL_MS = 1500L
private val FORM_WIDTH = 760.dp

// Widths of the content, not of the window: from the first the form takes two columns, and the second leaves room
// for the recent generations beside it.
private val COLUMNS_FROM = WIDE_LAYOUT
private val RUNS_BESIDE_FROM = WIDE_LAYOUT + 480.dp
private const val FORM_SHARE = 6f
private const val RUNS_SHARE = 5f
private val NUMBER_WIDTH = 110.dp

/** Generate cards or questions from a material (or from the mistakes in a topic) and follow the generations. */
@Composable
fun GerarScreen(model: GerarModel, canWrite: Boolean, onLibrary: () -> Unit, onReview: (RunView) -> Unit) {
    LaunchedEffect(model) { model.load() }
    KeepUpToDate(model, canWrite)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Gerar", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag(SCREEN_TITLE_TAG))
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
        if (model.loaded) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val runs: @Composable () -> Unit = { RunsList(model, canWrite, onReview) }
                when {
                    maxWidth >= RUNS_BESIDE_FROM -> RunsBeside(model, canWrite, onLibrary, runs)
                    maxWidth >= COLUMNS_FROM -> FormColumn(model, canWrite, onLibrary, Modifier.fillMaxSize(), runs)
                    else -> Stacked(model, canWrite, onLibrary, runs)
                }
            }
        }
    }
}

/** The widest window: the form on one side and the recent generations on the other, each scrolling on its own. */
@Composable
private fun RunsBeside(model: GerarModel, canWrite: Boolean, onLibrary: () -> Unit, runs: @Composable () -> Unit) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        FormColumn(model, canWrite, onLibrary, Modifier.weight(FORM_SHARE))
        Scrolling(Modifier.weight(RUNS_SHARE).fillMaxHeight().testTag("generate-runs-side")) { runs() }
    }
}

/**
 * The form with "De onde" and "O que gerar" side by side. The cost and the button follow what is above them and stay
 * in sight when that no longer fits and scrolls.
 */
@Composable
private fun FormColumn(
    model: GerarModel,
    canWrite: Boolean,
    onLibrary: () -> Unit,
    modifier: Modifier,
    below: @Composable () -> Unit = {},
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val empty = model.trainTopic == null && model.indexed.isEmpty()
        Scrolling(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            if (empty) {
                NoMaterial(onLibrary)
            } else {
                SideBySide({ Source(model, canWrite) }, { OutputBlock(model) })
                ExtraBlock(model)
            }
            below()
        }
        if (!empty) {
            FormError(model)
            SubmitBlock(model, canWrite)
        }
    }
}

/**
 * Two halves, the first at least as tall as the second. The second is measured first instead of asking for intrinsic
 * heights, which come out too short for rows that wrap.
 */
@Composable
private fun SideBySide(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    Layout(listOf(first, second)) { (firsts, seconds), constraints ->
        val gap = 12.dp.roundToPx()
        val half = (constraints.maxWidth - gap) / 2
        val right = seconds.single().measure(Constraints(minWidth = half, maxWidth = half))
        val left = firsts.single().measure(Constraints(minWidth = half, maxWidth = half, minHeight = right.height))
        layout(constraints.maxWidth, maxOf(left.height, right.height)) {
            left.placeRelative(0, 0)
            right.placeRelative(half + gap, 0)
        }
    }
}

/** A narrow window: everything in one column, scrolling together. */
@Composable
private fun Stacked(model: GerarModel, canWrite: Boolean, onLibrary: () -> Unit, runs: @Composable () -> Unit) {
    Scrolling(Modifier.fillMaxSize()) {
        Column(Modifier.widthIn(max = FORM_WIDTH), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (model.trainTopic == null && model.indexed.isEmpty()) {
                NoMaterial(onLibrary)
            } else {
                FormError(model)
                Source(model, canWrite)
                OutputBlock(model)
                ExtraBlock(model)
                SubmitBlock(model, canWrite)
            }
            runs()
        }
    }
}

@Composable
private fun Scrolling(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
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
private fun FormError(model: GerarModel) {
    model.formError?.let {
        Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("generate-error"))
        if (model.refusedForSetup) SetupLink()
    }
}

/** Where the items come from: a material or, in a training, the mistakes of a topic. */
@Composable
private fun Source(model: GerarModel, canWrite: Boolean, modifier: Modifier = Modifier) {
    if (model.trainTopic == null) {
        SourceBlock(model, canWrite, modifier)
    } else {
        Block(modifier) { TrainingBanner(model) }
    }
}

@Composable
private fun Block(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/** A title or a label with the "?" that explains it. */
@Composable
private fun Heading(text: String, help: String?, tag: String, style: TextStyle = LocalTextStyle.current) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = style)
        help?.let { HelpButton("Ajuda: $text", it, Modifier.testTag("$tag-help")) }
    }
}

@Composable
private fun SubmitBlock(model: GerarModel, canWrite: Boolean) {
    val scope = rememberCoroutineScope()
    Block {
        FieldMessage(model, "materialId")
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                model.estimate?.let { estimateText(it.estimatedUsd) }.orEmpty(),
                Modifier.testTag("generate-estimate"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
private fun SourceBlock(model: GerarModel, canWrite: Boolean, modifier: Modifier) {
    val material = model.material ?: return
    Block(modifier) {
        Heading(
            "De onde",
            "Os itens saem do material escolhido. As tags só encurtam a lista: o material precisa ter todas as " +
                "marcadas.",
            "generate-source",
            MaterialTheme.typography.titleMedium,
        )
        TagFilter(model.narrowing, model::toggleTag, model::clearFilter)
        Chooser(
            "generate-material",
            "Material",
            material.title,
            model.candidates.map { entry -> Choice(entry.title) { model.chooseMaterial(entry.id) } },
        )
        if (model.candidates.isEmpty()) {
            Notice(
                "Nenhum material com todas as tags escolhidas.",
                MaterialTheme.colorScheme.primary,
                Modifier.testTag("generate-no-candidates"),
            )
        }
        PageFields(model, material.pageCount)
        SubjectLine(model, material, canWrite)
    }
}

/** What is out of the ordinary about the material, in a label with the "?" that says what follows from it. */
@Composable
private fun Flag(label: String, help: String, tag: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Pill(label, LocalPalette.current.warning, Modifier.testTag(tag))
        HelpButton("Ajuda: $label", help, Modifier.testTag("$tag-help"))
    }
}

private fun analysisFlag(material: MaterialView): String? = when (material.analysis.state) {
    AnalysisState.DONE -> null
    AnalysisState.NONE -> "Sem análise"
    AnalysisState.FAILED -> "A análise falhou"
    AnalysisState.ANALYZING, AnalysisState.PAUSED -> analysisLabel(material)
}

@Composable
private fun SubjectLine(model: GerarModel, material: MaterialView, canWrite: Boolean) {
    var editing by remember { mutableStateOf(false) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Disciplina: ${material.subject.value}",
            Modifier.testTag("generate-subject"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton({ editing = true }, Modifier.testTag("generate-subject-change"), enabled = canWrite) {
            Text("Alterar")
        }
        analysisFlag(material)?.let { label ->
            val failure = material.analysis.errorDetail?.let { "$it. " }.orEmpty()
            Flag(
                label,
                failure + "Os itens usam só a disciplina e a revisão de relevância, sem separar texto motivador por " +
                    "trecho. A análise pode terminar depois.",
                "generate-fallback",
            )
        }
        if (model.estimate?.onlyQuestions == true) {
            Flag(
                "Só questões",
                "Este material parece ser só de questões. Serão geradas questões novas inspiradas nelas e cards " +
                    "apenas das regras que o gabarito ou o comentário explicam.",
                "generate-only-questions",
            )
        }
    }
    if (editing) SubjectDialog(model, material) { editing = false }
}

@Composable
private fun SubjectDialog(model: GerarModel, material: MaterialView, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(material.subject.informed.orEmpty()) }
    var problem: String? by remember { mutableStateOf(null) }
    val confirm: () -> Unit = {
        scope.launch {
            problem = model.setSubject(material.id, text)
            if (problem == null) onClose()
        }
    }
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
                    onConfirm = confirm,
                )
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                confirm,
                Modifier.testTag("generate-subject-confirm"),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

@Composable
private fun PageFields(model: GerarModel, pageCount: Int?) {
    Column {
        Heading(
            "Páginas (opcional)",
            "Em branco usa o material inteiro. Só números" + (pageCount?.let { ", de 1 a $it." } ?: "."),
            "generate-pages",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            NumberField(model, "pageFrom", "início", model.form.pageFrom, model::typePageFrom)
            Text("até", color = MaterialTheme.colorScheme.onSurfaceVariant)
            NumberField(model, "pageTo", "fim", model.form.pageTo, model::typePageTo)
        }
        FieldMessage(model, "pageFrom")
        FieldMessage(model, "pageTo")
    }
}

@Composable
private fun NumberField(
    model: GerarModel,
    field: String,
    placeholder: String,
    value: String,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        onChange,
        Modifier.width(NUMBER_WIDTH).testTag("generate-$field"),
        placeholder = { Text(placeholder) },
        singleLine = true,
        isError = field in model.fieldErrors,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

/** What to generate, of which type and how many. */
@Composable
private fun OutputBlock(model: GerarModel, modifier: Modifier = Modifier) {
    val form = model.form
    val cards = form.kind == GenerationKind.CARDS
    val types = if (cards) CARD_TYPES else QUESTION_PROFILES
    val kinds = GenerationKind.entries
    Block(modifier) {
        Heading(
            "O que gerar",
            "Escolha o formato dos itens. De 1 a ${form.kind.most} por geração.",
            "generate-output",
            MaterialTheme.typography.titleMedium,
        )
        Segmented(
            kinds.map { it.label },
            form.kind.ordinal,
            { model.chooseKind(kinds[it]) },
            { "generate-kind-${kinds[it].wire}" },
        )
        Labeled(if (cards) "Tipo de card" else "Perfil da questão") {
            val keys = types.keys.toList()
            Segmented(
                types.values.toList(),
                keys.indexOf(form.subtype),
                { model.chooseSubtype(keys[it]) },
                { "generate-type-$it" },
            )
        }
        Labeled("Quantidade") { Quantity(model) }
    }
}

@Composable
private fun Labeled(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun Quantity(model: GerarModel) {
    val form = model.form
    val asked = form.quantity.toIntOrNull() ?: 0
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(
            { model.typeQuantity((asked - 1).toString()) },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("generate-quantity-less"),
            enabled = asked > 1,
        ) { Text("−") }
        NumberField(model, "quantity", "", form.quantity, model::typeQuantity)
        OutlinedButton(
            { model.typeQuantity((asked + 1).toString()) },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("generate-quantity-more"),
            enabled = asked < form.kind.most,
        ) { Text("+") }
    }
    FieldMessage(model, "quantity")
}

/** The topic, the instructions and the variations: folded until wanted, open while they hold something. */
@Composable
private fun ExtraBlock(model: GerarModel) {
    var chosen by remember { mutableStateOf(false) }
    val form = model.form
    val inUse = form.topicName.isNotEmpty() || form.instructions.isNotEmpty() || form.variations
    val refused = listOf("instructions", "variations", "topicId").any { it in model.fieldErrors }
    val open = chosen || inUse || refused
    Block {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { chosen = !open }.heightIn(min = TOUCH_TARGET)
                .testTag("generate-extras"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text((if (open) "▾" else "▸") + " Ajustes opcionais", style = MaterialTheme.typography.titleMedium)
            Text(
                "tópico, instruções, variações",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (open) {
            if (model.trainTopic == null) TopicNameField(model)
            ExtraFields(model)
        }
    }
}

/** The topic every item of the run goes to, with the existing ones that match what was typed. */
@Composable
private fun TopicNameField(model: GerarModel) {
    Column {
        Heading(
            "Tópico",
            "Todos os itens desta geração entram neste tópico. Vazio: o modelo escolhe, reaproveitando os tópicos " +
                "que já existem.",
            "generate-topic",
        )
        TopicField(
            model.form.topicName,
            "generate-topic",
            "",
            "Automático: o modelo escolhe",
            onChange = model::typeTopicName,
        )
    }
}

/** What the person wants on top of the type. */
@Composable
private fun ExtraFields(model: GerarModel) {
    val form = model.form
    Column {
        Heading(
            "Instruções para o modelo",
            "Peça um foco ou um estilo, por exemplo \"só questões de aplicação\" ou \"use números inteiros\". " +
                "A fonte e a citação continuam obrigatórias.",
            "generate-instructions",
        )
        OutlinedTextField(
            form.instructions,
            model::typeInstructions,
            Modifier.fillMaxWidth().testTag("generate-instructions"),
            placeholder = { Text("Ex.: só questões de aplicação") },
            minLines = 3,
            isError = "instructions" in model.fieldErrors,
        )
        Text(
            "${form.instructions.length}/$MAX_INSTRUCTIONS_SHOWN",
            Modifier.align(Alignment.End),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FieldMessage(model, "instructions")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(form.variations, model::chooseVariations, Modifier.testTag("generate-variations"))
        Text("Criar variações dos itens já aprovados")
        HelpButton(
            "Ajuda: variações",
            "Os itens aprovados mais recentes deste material ou tópico servem de modelo: o modelo escreve itens " +
                "novos sobre a mesma ideia, com outra forma ou outros dados.",
            Modifier.testTag("generate-variations-help"),
        )
    }
    FieldMessage(model, "variations")
}

@Composable
private fun FieldMessage(model: GerarModel, field: String) {
    model.fieldErrors[field]?.let {
        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("generate-error-$field"))
    }
}
