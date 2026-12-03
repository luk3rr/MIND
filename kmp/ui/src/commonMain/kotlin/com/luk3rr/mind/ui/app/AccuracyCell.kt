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
import com.luk3rr.mind.ui.controls.Meter
import com.luk3rr.mind.ui.theme.LocalPalette

private const val GOOD_ACCURACY = 0.8
private const val FAIR_ACCURACY = 0.6

/** The width of a column of accuracy. */
internal val ACCURACY_WIDTH = 96.dp

/** An accuracy as a number and a short bar in its color, with a warning while there are few answers. */
@Composable
internal fun Accuracy(rate: Double?, fewData: Boolean) {
    val palette = LocalPalette.current
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(percent(rate))
        rate?.let {
            val color = when {
                it >= GOOD_ACCURACY -> palette.success
                it >= FAIR_ACCURACY -> palette.warning
                else -> palette.danger
            }
            Meter(it, color)
        }
        if (fewData) {
            Text(
                "poucos dados",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
