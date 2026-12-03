/*
 * Filename: CalibrationCard.kt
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
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.Calibration
import com.luk3rr.mind.core.contract.CalibrationFlag
import com.luk3rr.mind.core.contract.CalibrationLevel
import com.luk3rr.mind.core.contract.CalibrationTopic
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.controls.textColumn
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private val LEVEL_NAMES = listOf("Chute", "Acho que sim", "Certeza")
private val NAME_WIDTH = 130.dp
private val COUNT_WIDTH = 80.dp
private val FLAG_WIDTH = 150.dp

/** How often the answers were right at each level of confidence, and where certainty was most often wrong. */
@Composable
internal fun CalibrationCard(calibration: Calibration) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Text("Calibração", style = MaterialTheme.typography.titleMedium)
            if (!calibration.hasData) {
                Text("Responda questões com a confiança marcada para ver a calibração.")
            }
            DataTable(levelColumns(), calibration.levels, { it.level }, rowTag = { "calibration-${it.level}" })
            if (calibration.topics.isNotEmpty()) {
                DataTable(topicColumns(), calibration.topics, { it.topicId }, rowTag = { "confident-${it.topicId}" })
            }
        }
    }
}

private fun levelColumns() = listOf(
    textColumn<CalibrationLevel>("Confiança", NAME_WIDTH, grow = 1f, primary = true) { LEVEL_NAMES[it.level - 1] },
    textColumn("Respostas", COUNT_WIDTH, numeric = true) { it.answers.toString() },
    textColumn("Certas", COUNT_WIDTH, numeric = true) { it.correct.toString() },
    textColumn("Acerto", COUNT_WIDTH, numeric = true, primary = true) { percent(it.rate) },
    TableColumn("", FLAG_WIDTH, primary = true) {
        if (it.flag == CalibrationFlag.OVERCONFIDENT) Pill("excesso de confiança", LocalPalette.current.warning)
    },
)

private fun topicColumns() = listOf(
    textColumn<CalibrationTopic>("Tópico", NAME_WIDTH, grow = 1f, primary = true) { it.name },
    textColumn("Erros com certeza", FLAG_WIDTH, numeric = true, primary = true) { it.confidentWrong.toString() },
)
