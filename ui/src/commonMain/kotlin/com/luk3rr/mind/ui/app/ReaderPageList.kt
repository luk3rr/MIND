/*
 * Filename: ReaderPageList.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.ui.controls.CONTROL_SHAPE
import com.luk3rr.mind.ui.controls.FastScroller
import com.luk3rr.mind.ui.controls.SCROLLER_WIDTH
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.delay
import kotlin.math.ceil

/** The narrowest a miniature gets before the grid has one column less. */
private val NARROWEST_MINIATURE = 150.dp

/** Miniatures are drawn at widths that go in these steps, so dragging the panel does not redraw them all the way. */
private const val WIDTH_STEP = 80f

/** How long a miniature must stay in view before it is drawn: those scrolled past are not. */
private const val DRAW_AFTER_MS = 120L
private val SELECTED_BORDER = 2.dp

/** The tab of the pages: a miniature of each with its number, and a bar to cross them fast. */
@Composable
internal fun ReaderPageList(model: ReaderModel, go: (Int) -> Unit) {
    val info = model.info ?: return
    val grid = rememberLazyGridState()
    LaunchedEffect(model.page) {
        val visible = grid.layoutInfo.visibleItemsInfo
        if (visible.none { it.index == model.page - 1 }) grid.scrollToItem((model.page - 1).coerceAtLeast(0))
    }
    Box(Modifier.fillMaxSize().padding(top = Space.s)) {
        LazyVerticalGrid(
            GridCells.Adaptive(NARROWEST_MINIATURE),
            Modifier.fillMaxSize().padding(end = SCROLLER_WIDTH).testTag("reader-page-list"),
            state = grid,
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            items(info.pageCount) { index ->
                Miniature(model, info.pages[index], index + 1, go)
            }
        }
        FastScroller(grid, { "Pág. ${it + 1}" }, "reader-page-scroller", Modifier.align(Alignment.CenterEnd))
    }
}

@Composable
private fun Miniature(model: ReaderModel, size: PageSize, number: Int, go: (Int) -> Unit) {
    val current = number == model.page
    val fill = if (current) LocalPalette.current.raised else Color.Transparent
    val edge = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier.fillMaxWidth().clip(CONTROL_SHAPE).background(fill)
            .clickable(role = Role.Button) { go(number) }.semantics { selected = current }
            .testTag("reader-page-link-$number").padding(Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().aspectRatio((size.width / size.height).toFloat())
                .border(if (current) SELECTED_BORDER else 1.dp, edge).background(Color.White),
        ) {
            Picture(model, size, number, maxWidth)
        }
        Text("$number", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The picture of a miniature; the one of before stays while it is drawn again. */
@Composable
private fun Picture(model: ReaderModel, size: PageSize, number: Int, width: Dp) {
    val density = LocalDensity.current.density
    val stepped = ceil(width.value / WIDTH_STEP) * WIDTH_STEP
    val scale = drawScale(size, (stepped / size.width).toFloat(), density)
    var picture: ImageBitmap? by remember(model, number) { mutableStateOf(null) }
    LaunchedEffect(model, number, scale, model.arrangement) {
        delay(DRAW_AFTER_MS)
        model.miniature(number, scale)?.let { drawn ->
            // A miniature that cannot be shown stays blank: the page itself says what is wrong with it.
            picture = survive({ null }) { decodePicture(drawn.png) }
        }
    }
    picture?.let {
        Image(
            it,
            null,
            Modifier.fillMaxSize().testTag("reader-miniature-$number"),
            contentScale = ContentScale.FillBounds,
        )
    }
}
