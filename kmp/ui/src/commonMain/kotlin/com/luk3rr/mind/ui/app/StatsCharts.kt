/*
 * Filename: StatsCharts.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import com.luk3rr.mind.core.contract.ActivityDay
import com.luk3rr.mind.core.contract.DayTime
import com.luk3rr.mind.core.contract.Retention
import com.luk3rr.mind.core.contract.TimeSource
import kotlin.math.max
import kotlin.math.roundToInt

private const val PERCENT = 100f
private const val SECONDS_PER_MINUTE = 60
private const val MINUTES_PER_HOUR = 60
private const val DATE_PARTS = 3

/** "10/03" for "2026-03-10". */
fun shortDay(day: String): String = day.split("-").let { if (it.size == DATE_PARTS) "${it.last()}/${it[1]}" else day }

/** "45 min" or "1 h 05 min". */
fun formatDuration(seconds: Int): String {
    val minutes = seconds / SECONDS_PER_MINUTE
    if (minutes < MINUTES_PER_HOUR) return "$minutes min"
    return "${minutes / MINUTES_PER_HOUR} h ${(minutes % MINUTES_PER_HOUR).toString().padStart(2, '0')} min"
}

/** The share of mature cards remembered on each day. */
@Composable
internal fun RetentionChart(retention: Retention) {
    val columns = retention.days.map {
        val text = if (it.reviews == 0) "sem revisões" else "${percent(it.rate)} em ${it.reviews} revisões"
        ChartColumn(shortDay(it.day), "${shortDay(it.day)}: $text", listOf(it.rate?.let { r -> r.toFloat() * PERCENT }))
    }
    ChartBlock(
        "Retenção (30 dias)",
        "Revisões de cards maduros avaliadas como Difícil ou melhor. No período: ${percent(retention.rate)}.",
        "retention",
        ChartData(ChartKind.LINE, listOf(ChartSeries("Retenção", seriesColors()[0])), columns, PERCENT, "100%"),
        ChartTable(
            listOf("Dia", "Revisões", "Retenção"),
            retention.days.filter { it.reviews > 0 }
                .map { listOf(shortDay(it.day), "${it.reviews}", percent(it.rate)) },
        ),
    )
}

/** Cards reviewed and questions answered on each day, one on top of the other. */
@Composable
internal fun ActivityChart(activity: List<ActivityDay>) {
    val colors = seriesColors()
    val columns = activity.map {
        ChartColumn(
            shortDay(it.day),
            "${shortDay(it.day)}: ${it.reviews} revisões, ${it.attempts} respostas",
            listOf(it.reviews.toFloat(), it.attempts.toFloat()),
        )
    }
    val top = max(1, activity.maxOfOrNull { it.reviews + it.attempts } ?: 0)
    ChartBlock(
        "Atividade (30 dias)",
        null,
        "activity",
        ChartData(
            ChartKind.STACKED_BARS,
            listOf(ChartSeries("Cards", colors[0]), ChartSeries("Questões", colors[1])),
            columns,
            top.toFloat(),
            "$top",
        ),
        ChartTable(
            listOf("Dia", "Cards", "Questões"),
            activity.filter { it.total > 0 }.map { listOf(shortDay(it.day), "${it.reviews}", "${it.attempts}") },
        ),
    )
}

private fun bySource(day: DayTime): List<Pair<TimeSource, Int>> = listOf(
    TimeSource.CARDS to day.cards,
    TimeSource.PRACTICE to day.practice,
    TimeSource.READING to day.reading,
    TimeSource.MANUAL to day.manual,
)

/** "Cards 12 min, Leitura 5 min": the sources of a day that have time. */
private fun sources(day: DayTime): String = bySource(day).filter { it.second > 0 }
    .joinToString(", ") { "${sourceLabel(it.first)} ${formatDuration(it.second)}" }
    .ifEmpty { "sem tempo" }

/** The time studied on each day, by where it came from. */
@Composable
internal fun TimeChart(days: List<DayTime>) {
    val colors = seriesColors()
    val columns = days.map { day ->
        ChartColumn(
            shortDay(day.day),
            "${shortDay(day.day)}: ${sources(day)}",
            bySource(day).map { it.second.toFloat() / SECONDS_PER_MINUTE },
        )
    }
    val top = max(1, columns.maxOfOrNull { column -> column.values.sumOf { it?.toDouble() ?: 0.0 }.roundToInt() } ?: 0)
    ChartBlock(
        "Tempo por dia",
        null,
        "time",
        ChartData(
            ChartKind.STACKED_BARS,
            TimeSource.entries.mapIndexed { index, source -> ChartSeries(sourceLabel(source), colors[index]) },
            columns,
            top.toFloat(),
            "$top min",
        ),
        ChartTable(
            listOf("Dia") + TimeSource.entries.map(::sourceLabel),
            days.filter { day -> bySource(day).any { it.second > 0 } }.map { day ->
                listOf(shortDay(day.day)) +
                    bySource(day).map { (_, seconds) -> if (seconds > 0) formatDuration(seconds) else "—" }
            },
        ),
    )
}
