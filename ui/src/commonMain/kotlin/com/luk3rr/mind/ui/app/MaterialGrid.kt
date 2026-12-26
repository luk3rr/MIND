/*
 * Filename: MaterialGrid.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.MaterialView

private val CARD_WIDTH = 170.dp

/** As many covers in a line as the width takes, and never less than two, so a narrow phone does not show one. */
private object CoverColumns : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val count = maxOf(2, availableSize / CARD_WIDTH.roundToPx())
        val width = availableSize - spacing * (count - 1)
        return List(count) { width / count + if (it < width % count) 1 else 0 }
    }
}

/** All the materials as covers, under a [header] that scrolls away with them. */
@Composable
internal fun MaterialGrid(materials: List<MaterialView>, handlers: MaterialHandlers, header: @Composable () -> Unit) {
    BrowsingGrid(handlers.model.grid, CoverColumns, GridTags("material-grid", "material-scrollbar", "material-top")) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) { header() }
        items(materials, key = { it.id }) { MaterialCard(it, handlers) }
    }
}
