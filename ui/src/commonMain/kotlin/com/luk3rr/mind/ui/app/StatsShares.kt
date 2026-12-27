/*
 * Filename: StatsShares.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.TopicStat
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.Meter
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.controls.actionColumn
import com.luk3rr.mind.ui.controls.textColumn
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlin.math.roundToInt

private const val PERCENT = 100
private val NAME_WIDTH = 130.dp
private val NUMBER_WIDTH = 84.dp
private val BAR_WIDTH = 60.dp
private val ACTION_WIDTH = 100.dp

private class Share(val name: String, val seconds: Int, val fraction: Double)

/** How the time studied is split, by topic or by material, in the order given. */
@Composable
internal fun Shares(title: String, rows: List<Pair<String, Int>>, total: Int) {
    val shares = rows.map { (name, seconds) -> Share(name, seconds, seconds.toDouble() / total) }
    val columns = listOf(
        textColumn<Share>("Nome", NAME_WIDTH, grow = 1f, primary = true) { it.name },
        textColumn("Tempo", NUMBER_WIDTH, numeric = true, primary = true) { formatDuration(it.seconds) },
        textColumn("Parte", NUMBER_WIDTH, numeric = true, primary = true) {
            "${(it.fraction * PERCENT).roundToInt()}%"
        },
        TableColumn("", BAR_WIDTH) { Meter(it.fraction, LocalPalette.current.accent) },
    )
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            DataTable(columns, shares, { it.name }, rowTag = { "share-${it.name}" })
        }
    }
}

/** The topics with the lowest accuracy, each with a way to generate practice for it. */
@Composable
internal fun WeakTopicsCard(weakest: List<TopicStat>, canWrite: Boolean, onTrain: (Int) -> Unit) {
    val trainable = weakest.filter { it.topicId != null && it.name != null }
    if (trainable.isEmpty()) return
    val columns = listOfNotNull(
        textColumn<TopicStat>("Tópico", NAME_WIDTH, grow = 1f, primary = true) { it.name.orEmpty() },
        textColumn("Eventos", NUMBER_WIDTH, numeric = true) { it.events.toString() },
        TableColumn<TopicStat>("Acerto", ACCURACY_WIDTH, numeric = true, primary = true) {
            Accuracy(it.accuracy, false)
        },
        actionColumn<TopicStat>(ACTION_WIDTH) { topic ->
            OutlinedButton({ onTrain(checkNotNull(topic.topicId)) }, Modifier.testTag("weak-train-${topic.topicId}")) {
                Text("Treinar")
            }
        }.takeIf { canWrite },
    )
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Text("Tópicos para reforçar", style = MaterialTheme.typography.titleMedium)
            Text(
                "Os de menor acerto entre os que já têm respostas suficientes.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DataTable(columns, trainable, { checkNotNull(it.topicId) }, rowTag = { "weak-${it.topicId}" })
        }
    }
}
