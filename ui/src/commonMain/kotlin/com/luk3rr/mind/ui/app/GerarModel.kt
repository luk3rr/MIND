/*
 * Filename: GerarModel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.GenerationEstimate
import com.luk3rr.mind.core.contract.GenerationRequest
import com.luk3rr.mind.core.contract.GenerationRunInput
import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.MaterialSubjectInput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

private const val MOST_CARDS = 60
private const val MOST_QUESTIONS = 30

/** What a run makes. */
internal enum class GenerationKind(val wire: String, val label: String, val most: Int) {
    CARDS("card", "Cards", MOST_CARDS),
    QUESTIONS("question", "Questões", MOST_QUESTIONS),
}

/** The types of card and the profiles of question, by the name the core knows. */
internal val CARD_TYPES = linkedMapOf(
    "qa" to "Pergunta e resposta",
    "cloze" to "Lacuna",
    "compare" to "Comparação (X vs Y)",
    "true_false" to "Verdadeiro ou falso",
)
internal val QUESTION_PROFILES = linkedMapOf(
    "certo_errado" to "Certo ou errado",
    "multiple_choice_4" to "Múltipla escolha (4)",
    "multiple_choice_5" to "Múltipla escolha (5)",
    "calculation_4" to "Cálculo (4 alternativas)",
    "calculation_5" to "Cálculo (5 alternativas)",
)

internal const val MAX_INSTRUCTIONS_SHOWN = 500
private const val PAGE_DIGITS = 5
private const val QUANTITY_DIGITS = 3
private const val DEFAULT_QUANTITY = "20"
private const val MAX_ASKED = 200
private const val MAX_TOPIC_TEXT = 200
private const val FIRST_PAGE = 1

/** The fields whose message is shown next to them; a refusal about anything else is shown above the form. */
private val SHOWN_FIELDS =
    setOf("pageFrom", "pageTo", "quantity", "instructions", "variations", "materialId", "topicId")

private fun digits(value: String, most: Int) = value.filter { it in '0'..'9' }.take(most)

/** What the person filled in to ask for a generation. */
internal data class GenerationForm(
    val materialId: Int? = null,
    val pageFrom: String = "",
    val pageTo: String = "",
    val kind: GenerationKind = GenerationKind.CARDS,
    val subtype: String = "qa",
    val quantity: String = DEFAULT_QUANTITY,
    val topicName: String = "",
    val instructions: String = "",
    val variations: Boolean = false,
) {
    /** The numbers that cannot even be sent to the core, with what to tell the person about each. */
    fun numberProblems(): Map<String, String> = listOfNotNull(
        ("quantity" to "Peça de 1 a ${kind.most} ${kind.label.lowercase()}.")
            .takeIf { (quantity.toIntOrNull() ?: 0) !in 1..MAX_ASKED },
        ("pageFrom" to "As páginas começam em 1.").takeIf { pageFrom.belowFirstPage() },
        ("pageTo" to "As páginas começam em 1.").takeIf { pageTo.belowFirstPage() },
    ).toMap()

    private fun String.belowFirstPage() = isNotEmpty() && toInt() < FIRST_PAGE

    /**
     * The request for the core, or `null` while there is nothing to generate from or a number cannot be sent. When
     * [trainTopic] is given the run trains on it, so the material, the pages and the topic name are left out.
     */
    fun request(workspaceId: Int, trainTopic: Int?, material: Int?): GenerationRequest? {
        val training = trainTopic != null
        if (numberProblems().keys.any { !training || it == "quantity" }) return null
        if (!training && material == null) return null
        return GenerationRequest(
            workspaceId = workspaceId,
            subtype = subtype,
            quantity = quantity.toInt(),
            kind = kind.wire,
            materialId = material.takeUnless { training },
            topicId = trainTopic,
            pageFrom = pageFrom.toIntOrNull().takeUnless { training },
            pageTo = pageTo.toIntOrNull().takeUnless { training },
            instructions = instructions.trim().ifEmpty { null },
            variations = true.takeIf { variations },
            topicName = topicName.trim().ifEmpty { null }.takeUnless { training },
        )
    }
}

private const val RUNS_PER_PAGE = 10

/** The generation screen of a workspace: the form, what it would cost and the generations made. */
@Suppress("TooManyFunctions") // one small function per thing the person can do on the screen
class GerarModel(private val core: CoreApi, private val workspaceId: Int) {
    var materials: List<MaterialView> by mutableStateOf(emptyList())
        private set
    var topics: List<TopicInfo> by mutableStateOf(emptyList())
        private set
    var runs: List<RunView> by mutableStateOf(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    val runsPosition = ListPosition(RUNS_PER_PAGE)

    /** The page of the generations that the search lets through, which also reads the names of what they came from. */
    fun runSlice() = runsPosition.slice(runs) { run ->
        val material = materials.firstOrNull { it.id == run.materialId }?.title.orEmpty()
        val topic = topics.firstOrNull { it.id == run.topicId }?.name.orEmpty()
        "$material $topic ${runText(run)}"
    }
    var error: String? by mutableStateOf(null)
        private set
    internal var form by mutableStateOf(GenerationForm())
        private set
    var estimate: GenerationEstimate? by mutableStateOf(null)
        private set
    var fieldErrors: Map<String, String> by mutableStateOf(emptyMap())
        private set
    var formError: String? by mutableStateOf(null)
        private set

    /** Whether the last start was refused for the lack of the key or the consent. */
    var refusedForSetup by mutableStateOf(false)
        private set
    var starting by mutableStateOf(false)
        private set
    private var trainTopicId: Int? by mutableStateOf(null)

    // The materials whose analysis this screen has already asked for, so a refusal is not asked again and again.
    private val askedAnalysis = mutableSetOf<Int>()

    /** The materials that can be generated from. */
    val indexed: List<MaterialView> get() = materials.filter { it.status == "indexed" }

    /** The tags, and which of them narrow the materials offered. */
    val narrowing = MaterialFilterState()

    /** The materials offered to choose from: those that can be generated from and pass the tags. */
    val candidates: List<MaterialView> get() = narrowing.apply(indexed)

    fun toggleTag(tag: String) = narrowing.toggleTag(tag)

    fun clearFilter() = narrowing.clear()

    /** The material of the form: the chosen one, else the first. */
    val material: MaterialView?
        get() = indexed.firstOrNull { it.id == form.materialId } ?: indexed.firstOrNull()

    /** The topic being trained; an unknown one leaves the screen in the normal form. */
    val trainTopic: TopicInfo? get() = topics.firstOrNull { it.id == trainTopicId }

    val running: Boolean get() = runs.any { it.active }

    val analyzing: Boolean get() = material?.analysis?.state == AnalysisState.ANALYZING

    internal val request: GenerationRequest?
        get() = form.request(workspaceId, trainTopic?.id, material?.id)

    suspend fun load() {
        loadMaterials()
        when (val result = core.topics.list(WorkspaceOnlyInput(workspaceId))) {
            is Result.Ok -> topics = result.data.topics
            is Result.Fail -> error = result.error.message
        }
        loadRuns()
        loaded = true
    }

    suspend fun loadMaterials() {
        when (val result = core.library.list(WorkspaceOnlyInput(workspaceId))) {
            is Result.Ok -> {
                materials = result.data.materials
                narrowing.update(result.data)
            }

            is Result.Fail -> error = result.error.message
        }
    }

    suspend fun loadRuns() {
        when (val result = core.review.generations(WorkspaceOnlyInput(workspaceId))) {
            is Result.Ok -> {
                runs = result.data.runs
                error = null
            }

            is Result.Fail -> error = result.error.message
        }
    }

    /** Generates new items on the chunks where the person went wrong in a topic. */
    fun train(topicId: Int) {
        trainTopicId = topicId
        clearMessages()
    }

    fun stopTraining() {
        trainTopicId = null
        clearMessages()
    }

    private fun edit(next: GenerationForm) {
        form = next
        clearMessages()
    }

    private fun clearMessages() {
        fieldErrors = emptyMap()
        formError = null
        refusedForSetup = false
    }

    fun chooseMaterial(id: Int) = edit(form.copy(materialId = id))

    internal fun chooseKind(kind: GenerationKind) {
        if (kind == form.kind) return
        val first = if (kind == GenerationKind.CARDS) CARD_TYPES.keys.first() else QUESTION_PROFILES.keys.first()
        edit(form.copy(kind = kind, subtype = first))
    }

    fun chooseSubtype(subtype: String) = edit(form.copy(subtype = subtype))

    fun typePageFrom(text: String) = edit(form.copy(pageFrom = digits(text, PAGE_DIGITS)))

    fun typePageTo(text: String) = edit(form.copy(pageTo = digits(text, PAGE_DIGITS)))

    fun typeQuantity(text: String) = edit(form.copy(quantity = digits(text, QUANTITY_DIGITS)))

    fun typeTopicName(text: String) = edit(form.copy(topicName = text.take(MAX_TOPIC_TEXT)))

    fun typeInstructions(text: String) = edit(form.copy(instructions = text.take(MAX_INSTRUCTIONS_SHOWN)))

    fun chooseVariations(on: Boolean) = edit(form.copy(variations = on))

    /** What the form as it is would cost; nothing while the core would refuse it. */
    suspend fun loadEstimate() {
        estimate = request?.let { (core.generation.estimate(it) as? Result.Ok)?.data }
    }

    /** Asks, once, for the analysis of the chosen material when it never had one. The generation does not wait. */
    suspend fun analyzeIfNeverAnalyzed() {
        val chosen = material?.takeIf { trainTopic == null && it.analysis.state == AnalysisState.NONE } ?: return
        if (!askedAnalysis.add(chosen.id)) return
        core.materials.analyze(MaterialIdInput(workspaceId, chosen.id))
        loadMaterials()
    }

    /** Changes the subject of a material; the message says why it was refused, `null` when it was changed. */
    suspend fun setSubject(id: Int, subject: String): String? =
        when (val result = core.library.setSubject(MaterialSubjectInput(workspaceId, id, subject))) {
            is Result.Ok -> {
                loadMaterials()
                loadEstimate()
                null
            }

            is Result.Fail -> result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
        }

    suspend fun start() {
        val asked = request
        if (asked == null) {
            fieldErrors = form.numberProblems()
            return
        }
        starting = true
        try {
            when (val result = core.generation.start(asked)) {
                is Result.Ok -> {
                    clearMessages()
                    loadRuns()
                }

                is Result.Fail -> refused(result)
            }
        } finally {
            starting = false
        }
    }

    private fun refused(result: Result.Fail) {
        val byField = result.error.fields.orEmpty().associate { it.field to it.message }
        fieldErrors = byField
        formError = result.error.message.takeIf { byField.keys.none { it in SHOWN_FIELDS } }
        refusedForSetup = result.error.asksForSetup()
    }

    suspend fun cancel(runId: Int) {
        val result = core.generation.cancel(GenerationRunInput(workspaceId, runId))
        loadRuns()
        if (result is Result.Fail) error = result.error.message
    }
}

internal val RunView.active: Boolean get() = status == "queued" || status == "running"
