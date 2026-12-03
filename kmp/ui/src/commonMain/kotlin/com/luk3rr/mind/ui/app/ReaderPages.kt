/*
 * Filename: ReaderPages.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.contract.ReaderInfo
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.roundToInt

private val GAP = 16.dp
private val MARGIN = 32.dp

/** Where a cited passage or a found text sits on screen: this far down the area, never above its page. */
private const val CITED_LINE = 0.3f

/** The page at this height of the area is the one being read. */
private const val READ_LINE = 0.25f

/** Pages are drawn at twentieths of a pixel per point, so small changes of width reuse a drawing. */
private const val SCALE_STEPS = 20.0
private const val MIN_SCALE = 0.25
private const val MAX_SCALE = 4.0
private const val WHEEL_ZOOM = 0.1f

private val HIT = Color(0x55FFC107)
private val CURRENT_HIT = Color(0x88FF7A00)
private val CITED = Color(0x5543A047)
private val SELECTED = Color(0x443F8CFF)

/** The sizes of the area and of the pages in it. */
private class Layout(val info: ReaderInfo, val width: Dp, val height: Dp, private val chosen: Float?) {
    /** A fixed zoom for every page, or each page as wide as the area (pages of other widths included). */
    fun zoomOf(page: Int): Float =
        chosen ?: ((width - MARGIN).value / info.pages[page - 1].width.toFloat()).coerceIn(MIN_ZOOM, MAX_ZOOM)

    val widest: Dp get() = (1..info.pageCount).maxOf { info.pages[it - 1].width.toFloat() * zoomOf(it) }.dp

    /** How many pixels to scroll into a page so that [jump] shows what it points at. */
    fun inset(jump: PageJump, density: Float): Int {
        val top = jump.top ?: return 0
        val pixels = (top.toFloat() * zoomOf(jump.page) - height.value * CITED_LINE) * density
        return pixels.roundToInt().coerceAtLeast(0)
    }
}

/** The pages of the document: one at a time, or all of them one after the other. */
@Composable
internal fun ReaderPages(model: ReaderModel, info: ReaderInfo, shown: ShownZoom, modifier: Modifier) {
    BoxWithConstraints(modifier.zoomWithTheWheel(model, shown).testTag("reader-area")) {
        val layout = Layout(info, maxWidth, maxHeight, model.zoom)
        val zoom = layout.zoomOf(model.page)
        LaunchedEffect(zoom) { shown.value = zoom }
        if (model.continuous) ContinuousPages(model, layout) else SinglePage(model, layout)
    }
}

/** Ctrl and the wheel zoom the page smoothly, as in a browser; the wheel alone scrolls. */
private fun Modifier.zoomWithTheWheel(model: ReaderModel, shown: ShownZoom) = pointerInput(model) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type == PointerEventType.Scroll && event.keyboardModifiers.isCtrlPressed) {
                val turned = event.changes.fold(0f) { sum, change -> sum + change.scrollDelta.y }
                model.zoomTo(shown.value * exp(-turned * WHEEL_ZOOM))
                event.changes.forEach { it.consume() }
            }
        }
    }
}

@Composable
private fun SinglePage(model: ReaderModel, layout: Layout) {
    val scroll: ScrollState = rememberScrollState()
    val density = LocalDensity.current.density
    LaunchedEffect(model.jump) { model.jump?.let { scroll.scrollTo(layout.inset(it, density)) } }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).horizontalScroll(rememberScrollState())) {
        Box(Modifier.width(maxOf(layout.width, layout.widest)), contentAlignment = Alignment.TopCenter) {
            PageView(model, layout.info.pages[model.page - 1], model.page, layout.zoomOf(model.page))
        }
    }
}

@Composable
private fun ContinuousPages(model: ReaderModel, layout: Layout) {
    val list: LazyListState = rememberLazyListState()
    val density = LocalDensity.current.density
    // Where the last jump left the list: what is seen there is the page asked for, even if it could not reach the top.
    var rest by remember { mutableStateOf(0 to 0) }
    LaunchedEffect(model.jump) {
        model.jump?.let {
            list.scrollToItem(it.page - 1, layout.inset(it, density))
            rest = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
        }
    }
    LaunchedEffect(model, list) {
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { position ->
            if (position != rest) {
                rest = -1 to -1
                val info = list.layoutInfo
                val line = info.viewportEndOffset * READ_LINE
                info.visibleItemsInfo.lastOrNull { it.offset <= line }?.let { model.seen(it.index + 1) }
            }
        }
    }
    Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
        LazyColumn(
            Modifier.width(maxOf(layout.width, layout.widest)).fillMaxHeight().testTag("reader-scroll"),
            state = list,
            verticalArrangement = Arrangement.spacedBy(GAP),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(layout.info.pageCount) { index ->
                PageView(model, layout.info.pages[index], index + 1, layout.zoomOf(index + 1))
            }
        }
    }
}

/** One page: its picture (the last one stays while it is redrawn), the cited passage and what the search found. */
@Composable
private fun PageView(model: ReaderModel, size: PageSize, number: Int, zoom: Float) {
    val density = LocalDensity.current.density
    val scale = ((zoom * density * SCALE_STEPS).roundToInt() / SCALE_STEPS).coerceIn(MIN_SCALE, MAX_SCALE)
    var picture: ImageBitmap? by remember(model, number) { mutableStateOf(null) }
    LaunchedEffect(model, number, scale) {
        model.image(number, scale)?.let { drawn -> picture = decodePicture(drawn.png) }
    }
    Box(
        Modifier.size((size.width.toFloat() * zoom).dp, (size.height.toFloat() * zoom).dp)
            .background(Color.White).testTag("reader-page-$number"),
    ) {
        picture?.let {
            Image(
                it,
                "Página $number",
                Modifier.fillMaxSize().testTag("reader-image-$number"),
                contentScale = ContentScale.FillBounds,
            )
        }
        SelectionLayer(model, size, number, zoom)
        model.citedOn(number).forEach { Mark(it, zoom, CITED, "reader-cited") }
        model.hitsOn(number).forEach { (hit, current) ->
            hit.rects.forEach { Mark(it, zoom, if (current) CURRENT_HIT else HIT, "reader-mark") }
        }
    }
}

@Composable
private fun Mark(box: PageBox, zoom: Float, color: Color, tag: String) {
    Box(
        Modifier.offset((box.x.toFloat() * zoom).dp, (box.y.toFloat() * zoom).dp)
            .size((box.width.toFloat() * zoom).dp, (box.height.toFloat() * zoom).dp)
            .background(color).testTag(tag),
    )
}

/** The rectangle being dragged or already picked on a page; while marking is on, dragging draws it. */
@Composable
private fun SelectionLayer(model: ReaderModel, size: PageSize, number: Int, zoom: Float) {
    val selection = model.selection
    val scope = rememberCoroutineScope()
    var dragged: PageBox? by remember { mutableStateOf(null) }
    val shown = dragged ?: selection.picked?.takeIf { it.page == number }?.area
    shown?.let {
        val points = PageBox(it.x * size.width, it.y * size.height, it.width * size.width, it.height * size.height)
        Mark(points, zoom, SELECTED, "reader-selected")
    }
    if (!selection.active) return
    Box(
        Modifier.fillMaxSize().testTag("reader-drag-$number").pointerInput(model, number) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                selection.clear()
                var to = down.position
                fun area() = areaBetween(
                    (down.position.x / this@pointerInput.size.width).toDouble(),
                    (down.position.y / this@pointerInput.size.height).toDouble(),
                    (to.x / this@pointerInput.size.width).toDouble(),
                    (to.y / this@pointerInput.size.height).toDouble(),
                )
                val ended = drag(down.id) { change ->
                    change.consume()
                    to = change.position
                    dragged = area()
                }
                val chosen = area()
                dragged = null
                if (ended && chosen != null) scope.launch { selection.choose(number, chosen, size) }
            }
        },
    )
}
