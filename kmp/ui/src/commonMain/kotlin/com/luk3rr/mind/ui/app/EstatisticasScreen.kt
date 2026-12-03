/*
 * Filename: EstatisticasScreen.kt
 * Created on: November 30, 2026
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.Calibration
import com.luk3rr.mind.core.contract.CalibrationFlag
import com.luk3rr.mind.core.contract.MaterialFocus
import com.luk3rr.mind.core.contract.MaterialStat
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import kotlin.math.roundToInt

private const val PERCENT = 100
private val LEVEL_NAMES = listOf("Chute", "Acho que sim", "Certeza")

fun days(count: Int): String = if (count == 1) "1 dia" else "$count dias"

fun percent(rate: Double?): String = rate?.let { "${(it * PERCENT).roundToInt()}%" } ?: "—"

fun focusLabel(focus: MaterialFocus?): String? = when (focus) {
    MaterialFocus.DUE -> "Tem cards vencidos"
    MaterialFocus.WEAK -> "Ponto fraco"
    MaterialFocus.UNSEEN -> "Ainda não estudado"
    MaterialFocus.REVIEW -> "Há itens para revisar"
    null -> null
}

/** The Statistics screen: streaks, retention, activity, calibration and the progress of each material. */
@Composable
fun EstatisticasScreen(
    model: StatsModel,
    topics: TopicsModel,
    canWrite: Boolean,
    onPretest: (MaterialStat) -> Unit,
    onTrain: (Int) -> Unit = {},
    onSeeItems: (Int) -> Unit = {},
) {
    LaunchedEffect(model) { model.load() }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "Estatísticas",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        when (val state = model.state) {
            StatsScreenState.Loading -> Text("Carregando…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            StatsScreenState.Empty -> NothingYet(model)
            is StatsScreenState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is StatsScreenState.Ready -> StatsReady(state.data, model, canWrite, onPretest) { onTrain(it) }
        }
        val figures = (model.state as? StatsScreenState.Ready)?.data?.overview?.topics.orEmpty()
        TopicosCard(topics, figures, canWrite, { onTrain(it.id) }, onSeeItems)
    }
}

/** Without reviews or answers there may still be time studied, by reading for instance. */
@Composable
private fun NothingYet(model: StatsModel) {
    Card(Modifier.fillMaxWidth()) {
        Text("Ainda não há revisões nem respostas. Estude alguns cards e volte aqui.", Modifier.padding(24.dp))
    }
    TimeSection(model)
}

@Composable
private fun StatsReady(
    data: StatsData,
    model: StatsModel,
    canWrite: Boolean,
    onPretest: (MaterialStat) -> Unit,
    onTrain: (Int) -> Unit,
) {
    val summary = data.overview.summary
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Figure("Sequência", days(summary.currentStreak), Modifier.weight(1f))
        Figure("Maior sequência", days(summary.longestStreak), Modifier.weight(1f))
        Figure("Retenção", percent(data.overview.retention.rate), Modifier.weight(1f))
        Figure("Revisões", summary.totalReviews.toString(), Modifier.weight(1f))
    }
    TodayCard(summary, model, canWrite)
    RetentionChart(data.overview.retention)
    ActivityChart(data.overview.activity)
    TimeSection(model)
    CalibrationCard(data.calibration)
    Materials(data.materials, model.materialsPosition, onPretest)
    WeakTopicsCard(data.overview.weakest, canWrite, onTrain)
}

/** The progress in each material, searched by title and in pages. */
@Composable
private fun Materials(all: List<MaterialStat>, position: ListPosition, onPretest: (MaterialStat) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Progresso por material", style = MaterialTheme.typography.titleMedium)
            if (all.isEmpty()) Text("Nenhum material ainda.")
            ListSearch(position, all.size, "Filtrar materiais", "progress-search")
            val slice = position.slice(all) { it.title }
            slice.items.forEach { Material(it, onPretest) }
            Pager(position, slice)
        }
    }
}

@Composable
private fun CalibrationCard(calibration: Calibration) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Calibração", style = MaterialTheme.typography.titleMedium)
            if (!calibration.hasData) {
                Text("Responda questões com a confiança marcada para ver a calibração.")
            }
            calibration.levels.forEach { level ->
                val warning = if (level.flag == CalibrationFlag.OVERCONFIDENT) " · excesso de confiança" else ""
                Text(
                    "${LEVEL_NAMES[level.level - 1]}: ${level.correct} de ${level.answers} (${percent(
                        level.rate,
                    )})$warning",
                )
            }
            calibration.topics.forEach { Text("${it.name}: ${it.confidentWrong} erros com certeza") }
        }
    }
}

@Composable
private fun Material(material: MaterialStat, onPretest: (MaterialStat) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            material.title + if (material.suggested) "  ·  sugerido" else "",
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            "${material.studied} de ${material.cards} cards estudados · ${material.due} vencidos · " +
                "acerto ${percent(material.accuracy)}" + if (material.smallSample) " (poucos dados)" else "",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Itens: ${material.created} gerados · ${material.toReview} esperando revisão · " +
                "${material.approved} aprovados · ${material.unseen} não estudados",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        focusLabel(material.focus)?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (material.questions > 0) {
            OutlinedButton(
                onClick = { onPretest(material) },
                modifier = Modifier.heightIn(min = TOUCH_TARGET).testTag("pretest-${material.materialId}"),
            ) { Text("Pré-teste") }
        }
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall)
        }
    }
}
