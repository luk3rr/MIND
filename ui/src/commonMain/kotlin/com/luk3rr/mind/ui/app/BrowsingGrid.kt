/*
 * Filename: BrowsingGrid.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.GridScrollbar
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** The room at the side of the grid where its scroll bar is. */
private val SCROLLBAR_ROOM = 14.dp

/** The test tags of a [BrowsingGrid]: the grid, its scroll bar and its way back to the top. */
internal class GridTags(val grid: String, val scrollbar: String, val top: String)

/**
 * A long grid of covers that draws only what is in sight, with a bar to drag it and, once it is scrolled, a way back
 * to the top.
 */
@Composable
internal fun BrowsingGrid(
    state: LazyGridState,
    columns: GridCells,
    tags: GridTags,
    content: LazyGridScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val away by remember(state) {
        derivedStateOf {
            state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0
        }
    }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns,
            Modifier.fillMaxSize().padding(end = SCROLLBAR_ROOM).testTag(tags.grid),
            state = state,
            // Room to scroll the last line out from under the way back to the top.
            contentPadding = PaddingValues(bottom = TOUCH_TARGET + Space.l),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.m),
            content = content,
        )
        GridScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight().testTag(tags.scrollbar))
        if (away) {
            OutlinedButton(
                { scope.launch { state.animateScrollToItem(0) } },
                Modifier.align(Alignment.BottomEnd).padding(end = SCROLLBAR_ROOM + Space.m, bottom = Space.m)
                    .testTag(tags.top),
            ) { Text("↑ Voltar ao topo") }
        }
    }
}
