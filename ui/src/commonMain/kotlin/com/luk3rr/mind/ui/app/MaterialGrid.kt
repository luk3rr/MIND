/*
 * Filename: MaterialGrid.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import com.luk3rr.mind.core.contract.MaterialView

/** All the materials as covers, under a [header] that scrolls away with them. */
@Composable
internal fun MaterialGrid(materials: List<MaterialView>, handlers: MaterialHandlers, header: @Composable () -> Unit) {
    val tags = GridTags("material-grid", "material-scrollbar", "material-top")
    BrowsingGrid(handlers.model.grid, coverColumns(), tags) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) { header() }
        items(materials, key = { it.id }) { MaterialCard(it, handlers) }
    }
}
