/*
 * Filename: MaterialGrid.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.ui.theme.Space

private val CARD_WIDTH = 170.dp

/** The materials as covers, as many in a line as the width takes; the screen scrolls, not the grid. */
@Composable
internal fun MaterialGrid(materials: List<MaterialView>, handlers: MaterialHandlers) {
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("material-grid")) {
        val columns = maxOf(2, (maxWidth / CARD_WIDTH).toInt())
        Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
            materials.chunked(columns).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                    line.forEach { material ->
                        key(material.id) { MaterialCard(material, handlers, Modifier.weight(1f)) }
                    }
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
