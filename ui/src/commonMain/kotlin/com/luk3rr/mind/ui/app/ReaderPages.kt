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
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.contract.ReaderInfo
import com.luk3rr.mind.ui.theme.PageMarks
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt

private val GAP = 16.dp

/** Where a cited passage or a found text sits on screen: this far down the area, never above its page. */
private const val CITED_LINE = 0.3f

/** The page at this height of the area is the one being read. */
private const val READ_LINE = 0.25f

private const val WHEEL_ZOOM = 0.1f

/** The sizes of the area and of the pages in it. */
private class Layout(
    val info: ReaderInfo,
    val width: Dp,
    val height: Dp,
    private val chosen: Float?,
    private val density: Float,
) {
    /** A fixed zoom for every page, or each page as wide as the area (pages of other widths included). */
    fun zoomOf(page: Int): Float = info.pages[page - 1].let {
        min(chosen ?: fitWidthZoom(it, width.value), measurableZoom(it, density))
    }

    val widest: Dp get() = (1..info.pageCount).maxOf { info.pages[it - 1].width.toFloat() * zoomOf(it) }.dp

    /** How many pixels to scroll into a page so that [jump] shows what it points at. */
    fun inset(jump: PageJump, density: Float): Int {
        val top = jump.top ?: return 0
        val pixels = (top.toFloat() * zoomOf(jump.page) - height.value * CITED_LINE) * density
        return pixels.roundToInt().coerceAtLeast(0)
    }
}

/**
 * Where the person is looking, which outlives the way of reading, and how the keys scroll what is on screen. [page] and
 * [offset] (pixels into it) are what the other way of reading opens at.
 */
internal class ViewSpot {
    var page = 1
    var offset = 0

    /** The last jump that was carried out, so a way of reading that starts later does not repeat it. */
    var applied: PageJump? = null

    /** The point of the area that a pinch held, which the next change of zoom keeps in place. */
    var anchor: Offset? = null

    /** Scrolls the pages by this many dp, smoothly, and tells how many pixels they moved; `null` before they exist. */
    var scroll: (suspend (Float) -> Float)? = null
}

/**
 * Keeps the point that was on screen when the zoom changes. The scroll is rescaled while composing, so the pages are
 * laid out with the new size and the new scroll in the same frame: there is no frame in between with the pages at the
 * wrong place.
 */
private class ZoomTrack<S>(var chosen: Float?, var zoom: Float, var state: S) {
    /** The scroll state to use now; [rescale] makes a new one from the one in use, given how much the zoom grew. */
    fun state(chosenNow: Float?, zoomNow: Float, rescale: (S, Float) -> S): S {
        if (chosenNow != chosen) {
            if (zoomNow != zoom) state = rescale(state, zoomNow / zoom)
            chosen = chosenNow
            zoom = zoomNow
        }
        return state
    }
}

/** Where the list rests after a jump or a zoom: what is seen there is not a page the person scrolled to. */
private class Rest(var at: Pair<Int, Int>)

/** The pages of the document: one at a time, or all of them one after the other. */
@Composable
internal fun ReaderPages(
    model: ReaderModel,
    info: ReaderInfo,
    shown: ShownZoom,
    modifier: Modifier,
    /** A tap, or a click that did not drag, over pages with nothing selected. */
    onTap: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val doubleClick = LocalViewConfiguration.current.doubleTapTimeoutMillis
    val driver = remember(model, density) { SelectionDriver(model, scope, density, doubleClick) }
    val tapped by rememberUpdatedState(onTap)
    val touch = remember(driver) { ReaderTouch(model, driver, density) { tapped() } }
    BoxWithConstraints(
        modifier.clipToBounds().drawOnThePages(model, density).touchThePages(touch).zoomWithTheWheel(model, shown)
            .selectWithThePointer(model, driver) { tapped() }
            .onGloballyPositioned {
                model.geometry.origin = it.positionInWindow()
                model.geometry.areaWidth = it.size.width.toFloat()
                model.geometry.areaHeight = it.size.height.toFloat()
            }.testTag("reader-area"),
    ) {
        val layout = Layout(info, maxWidth, maxHeight, model.zoom, density)
        val zoom = layout.zoomOf(model.page)
        val bounds = remember(info, maxWidth, maxHeight, density) {
            zoomBounds(info.pages, maxWidth.value, maxHeight.value, density)
        }
        LaunchedEffect(model, bounds, model.unheldZoom) { model.boundTo(bounds) }
        LaunchedEffect(zoom) {
            shown.value = zoom
            touch.shown = zoom
            model.spot.anchor = null
        }
        touch.turnsPages = !model.continuous && layout.widest <= layout.width
        Box(Modifier.fillMaxSize().previewOf(touch.pinch)) {
            if (model.continuous) ContinuousPages(model, layout, zoom) else SinglePage(model, layout, zoom)
        }
        SelectionHandles(model)
    }
}

/** The pages as a pinch holds them, before they are drawn at the new zoom. */
private fun Modifier.previewOf(pinch: Pinch?) = graphicsLayer {
    if (pinch != null) {
        scaleX = pinch.factor
        scaleY = pinch.factor
        transformOrigin = TransformOrigin(pinch.at.x / size.width, pinch.at.y / size.height)
    }
}

/** Fingers and the pen, seen before the pages scroll; the mouse is left to the other handlers. */
private fun Modifier.touchThePages(touch: ReaderTouch) = pointerInput(touch) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // Taken by the drawing, which comes before.
        if (down.isConsumed) return@awaitEachGesture
        with(touch) { handle(down) }
    }
}

/** The sideways scroll of the pages, which keeps the point held by a pinch where it was. */
@Composable
private fun sideways(model: ReaderModel, layout: Layout, zoom: Float): ScrollState {
    val density = LocalDensity.current.density
    val track = remember { ZoomTrack(model.zoom, zoom, ScrollState(0)) }
    return track.state(model.zoom, zoom) { old, ratio ->
        val area = layout.width.value * density
        val page = layout.info.pages[model.page - 1].width.toFloat() * zoom * density
        val before = ((area - page / ratio) / 2).coerceAtLeast(0f)
        val after = ((area - page) / 2).coerceAtLeast(0f)
        val held = model.spot.anchor?.x ?: 0f
        val offset = Snapshot.withoutReadObservation { old.value }
        ScrollState(((offset + held - before) * ratio + after - held).roundToInt().coerceAtLeast(0))
    }
}

/** Ctrl and the wheel zoom the page smoothly, as in a browser; the wheel alone scrolls. */
private fun Modifier.zoomWithTheWheel(model: ReaderModel, shown: ShownZoom) = pointerInput(model) {
    awaitPointerEventScope {
        // What the wheel turned that is not yet a step of the letter: a touchpad turns it by fractions.
        var pending = 0f
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type == PointerEventType.Scroll && event.keyboardModifiers.isCtrlPressed) {
                val turned = event.changes.fold(0f) { sum, change -> sum + change.scrollDelta.y }
                if (model.flowing) {
                    pending += turned
                    if (abs(pending) >= 1f) {
                        model.zoomBy(pending < 0, shown.value)
                        pending = 0f
                    }
                } else {
                    // From the zoom asked for, ahead of the one on screen when the wheel turns twice in a frame.
                    model.zoomTo((model.zoom ?: shown.value) * exp(-turned * WHEEL_ZOOM))
                }
                event.changes.forEach { it.consume() }
            }
        }
    }
}

@Composable
private fun SinglePage(model: ReaderModel, layout: Layout, zoom: Float) {
    val spot = model.spot
    val density = LocalDensity.current.density
    val track = remember { ZoomTrack(model.zoom, zoom, ScrollState(spot.offset)) }
    val scroll: ScrollState = track.state(model.zoom, zoom) { old, ratio ->
        val held = spot.anchor?.y ?: 0f
        val offset = Snapshot.withoutReadObservation { old.value }
        ScrollState(((offset + held) * ratio - held).roundToInt().coerceAtLeast(0))
    }
    LaunchedEffect(model.jump) {
        val jump = model.jump
        if (jump != null && jump !== spot.applied) {
            spot.applied = jump
            if (jump.toEnd) withFrameNanos {}
            scroll.scrollTo(if (jump.toEnd) scroll.maxValue else layout.inset(jump, density))
        }
    }
    LaunchedEffect(scroll) {
        snapshotFlow { model.page to scroll.value }.collect { (page, offset) ->
            spot.page = page
            spot.offset = offset
        }
    }
    DisposableEffect(scroll, density) {
        spot.scroll = { dp -> scroll.scrollBy(dp * density) }
        onDispose { spot.scroll = null }
    }
    val across = sideways(model, layout, zoom)
    Column(Modifier.fillMaxSize().verticalScroll(scroll).horizontalScroll(across)) {
        Box(Modifier.width(maxOf(layout.width, layout.widest)), contentAlignment = Alignment.TopCenter) {
            PageView(model, layout.info.pages[model.page - 1], model.page, layout.zoomOf(model.page))
        }
    }
}

@Composable
private fun ContinuousPages(model: ReaderModel, layout: Layout, zoom: Float) {
    val spot = model.spot
    val density = LocalDensity.current.density
    // Where the last jump left the list: what is seen there is the page asked for, even if it could not reach the top.
    val rest = remember { Rest(spot.page - 1 to spot.offset) }
    val track = remember { ZoomTrack(model.zoom, zoom, LazyListState(spot.page - 1, spot.offset)) }
    val list: LazyListState = track.state(model.zoom, zoom) { old, ratio ->
        val (index, offset) = Snapshot.withoutReadObservation {
            old.firstVisibleItemIndex to old.firstVisibleItemScrollOffset
        }
        val held = spot.anchor?.y ?: 0f
        val scaled = index to ((offset + held) * ratio - held).roundToInt()
        rest.at = scaled
        LazyListState(scaled.first, scaled.second)
    }
    LaunchedEffect(model.jump) {
        val jump = model.jump
        if (jump != null && jump !== spot.applied) {
            spot.applied = jump
            list.scrollToItem(jump.page - 1, layout.inset(jump, density))
            if (jump.toEnd && jump.page == layout.info.pageCount) list.scrollBy(Float.MAX_VALUE)
            rest.at = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
        }
    }
    DisposableEffect(list, density) {
        spot.scroll = { dp -> list.scrollBy(dp * density) }
        onDispose { spot.scroll = null }
    }
    LaunchedEffect(model, list) {
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { position ->
            spot.page = position.first + 1
            spot.offset = position.second
            if (position != rest.at) {
                rest.at = -1 to -1
                val info = list.layoutInfo
                val line = info.viewportEndOffset * READ_LINE
                info.visibleItemsInfo.lastOrNull { it.offset <= line }?.let { model.seen(it.index + 1) }
            }
        }
    }
    val across = sideways(model, layout, zoom)
    Box(Modifier.fillMaxSize().horizontalScroll(across)) {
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
    val scale = drawScale(size, zoom, density)
    var picture: ImageBitmap? by remember(model, number) { mutableStateOf(null) }
    LaunchedEffect(model, number, scale, model.arrangement) {
        model.image(number, scale)?.let { drawn ->
            picture = survive({
                model.drawingFailed("Não foi possível mostrar a página $number ($it).")
                null
            }) { decodePicture(drawn.png) }
        }
    }
    val geometry = model.geometry
    DisposableEffect(geometry, number) { onDispose { geometry.remove(number) } }
    Box(
        Modifier.size((size.width.toFloat() * zoom).dp, (size.height.toFloat() * zoom).dp)
            .onGloballyPositioned {
                val at = it.positionInWindow() - geometry.origin
                geometry.place(
                    number,
                    PageFrame(
                        at.x,
                        at.y,
                        it.size.width.toFloat(),
                        it.size.height.toFloat(),
                        zoom * density,
                    ),
                )
            }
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
        SelectionMarks(model, size, number, zoom)
        model.citedOn(number).forEach { Mark(it, zoom, PageMarks.cited, "reader-cited") }
        model.hitsOn(number).forEach { (hit, current) ->
            hit.rects.forEach { Mark(it, zoom, if (current) PageMarks.currentHit else PageMarks.hit, "reader-mark") }
        }
        InkLayer(model.ink, number, size.width.toFloat())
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

/** What is selected on a page: the text chosen (its lines are read when the page is in the selection) and the area. */
@Composable
private fun SelectionMarks(model: ReaderModel, size: PageSize, number: Int, zoom: Float) {
    val selection = model.selection
    val chosen = selection.text
    if (chosen != null && number in chosen.pages) {
        val layout = model.layouts[number]
        LaunchedEffect(model, number, layout == null) { if (layout == null) model.layoutOf(number) }
        layout?.let {
            chosen.boxesOn(number, it).forEach { box -> Mark(box, zoom, PageMarks.selected, "reader-selected") }
        }
    }
    (selection.drawing ?: selection.picked)?.takeIf { it.page == number }?.let {
        val area = it.area
        val points = PageBox(
            area.x * size.width,
            area.y * size.height,
            area.width * size.width,
            area.height * size.height,
        )
        Mark(points, zoom, PageMarks.selected, "reader-picked")
    }
}

/**
 * A drag over the pages selects text, a double or triple click a word or a line, and Alt with a drag draws an area; the
 * mouse only (fingers and the pen are handled by [ReaderTouch]). The pointer is followed from the whole area, so the
 * selection can cross from one page to another.
 */
private fun Modifier.selectWithThePointer(model: ReaderModel, driver: SelectionDriver, clicked: () -> Unit) =
    pointerInput(driver) {
        awaitEachGesture {
            val down = awaitFirstDown()
            if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            driver.byMouse()
            val keys = currentEvent.keyboardModifiers
            val plain = !model.selection.hasMarked && !keys.isAltPressed && !keys.isShiftPressed
            var dragged = false
            down.consume()
            driver.press(down.position.x, down.position.y, down.uptimeMillis, keys.isAltPressed, keys.isShiftPressed)
            drag(down.id) { change ->
                change.consume()
                dragged = dragged || (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                driver.move(change.position.x, change.position.y)
            }
            driver.release()
            // The second click of a double one has chosen a word: that is not a tap.
            if (plain && !dragged && !model.selection.hasMarked) clicked()
        }
    }
