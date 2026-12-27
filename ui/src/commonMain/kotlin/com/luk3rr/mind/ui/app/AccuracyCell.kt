/*
 * Filename: AccuracyCell.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.MeterValue
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.theme.LocalPalette

private const val GOOD_ACCURACY = 0.8
private const val FAIR_ACCURACY = 0.6

private val ACCURACY_WIDTH = 96.dp

/** The column of the accuracy of each row, drawn the same in every table: a bar and its number in one line. */
internal fun <T> accuracyColumn(of: (T) -> Double?, fewData: (T) -> Boolean = { false }): TableColumn<T> =
    TableColumn("Acerto", ACCURACY_WIDTH, numeric = true, primary = true, wide = true) { row ->
        Accuracy(of(row), fewData(row))
    }

/** An accuracy as a bar in its color and a number, with a warning while there are few answers. */
@Composable
private fun Accuracy(rate: Double?, fewData: Boolean) {
    val palette = LocalPalette.current
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val color = when {
            rate == null || rate >= GOOD_ACCURACY -> palette.success
            rate >= FAIR_ACCURACY -> palette.warning
            else -> palette.danger
        }
        MeterValue(rate, percent(rate), color)
        if (fewData) {
            Text(
                "poucos dados",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
