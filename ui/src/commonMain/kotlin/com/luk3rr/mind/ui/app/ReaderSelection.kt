/*
 * Filename: ReaderSelection.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ImageRef
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.core.contract.ReaderCropInput
import com.luk3rr.mind.core.contract.Result

/** A smaller rectangle than this, in fractions of the page, is a click and not a selection. */
private const val SMALLEST = 0.005

/** A rectangle chosen on a page, in fractions of it. */
data class PickedArea(val page: Int, val area: PageBox)

/** The rectangle between two points given in fractions of a page, or `null` when it is too small to mean something. */
internal fun areaBetween(x0: Double, y0: Double, x1: Double, y1: Double): PageBox? {
    val left = minOf(x0, x1).coerceIn(0.0, 1.0)
    val top = minOf(y0, y1).coerceIn(0.0, 1.0)
    val width = maxOf(x0, x1).coerceIn(0.0, 1.0) - left
    val height = maxOf(y0, y1).coerceIn(0.0, 1.0) - top
    return PageBox(left, top, width, height).takeIf { width > SMALLEST && height > SMALLEST }
}

/**
 * The text chosen on the pages: the first and last page it touches, the text and, on the first page, the box that holds
 * its lines as fractions of the page (to cut it as a picture), or `null` when that page has none of it.
 */
data class SelectedPassage(val firstPage: Int, val lastPage: Int, val text: String, val firstBox: PageBox?)

/** What the person marks on the pages of the reader: a passage to make a card of, or a part to cut as a picture. */
class ReaderSelection(private val core: CoreApi, private val workspaceId: Int, private val materialId: Int) {
    /** The rectangle being drawn with Alt and the pointer, before it is let go. */
    var drawing: PickedArea? by mutableStateOf(null)
        internal set

    /** The page whose text was asked for and has none: the pointer went down on it and there was nothing to select. */
    var withoutText: Int? by mutableStateOf(null)
        internal set
    var picked: PickedArea? by mutableStateOf(null)
        private set

    /** Where the text chosen with the pointer begins and ends, while there is one. */
    internal var text: TextSelection? by mutableStateOf(null)
        private set

    /** What the text chosen says and where, once the pointer is let go. */
    var passage: SelectedPassage? by mutableStateOf(null)
        private set

    /** Whether there is text, an area or a picture to let go of. */
    val hasSomething: Boolean get() = text != null || picked != null || picture != null

    /** Like [hasSomething], leaving out the empty selection that a click makes for an instant. */
    val hasMarked: Boolean get() = text?.isEmpty == false || picked != null || picture != null

    /** Chooses text, or clears the choice with `null`; the area and the picture of an earlier choice go away. */
    internal fun select(selection: TextSelection?) {
        clear()
        text = selection
    }

    /** Reads the text of the selection (the pages it touches are read first) and keeps it as the passage. */
    internal suspend fun settle(layoutOf: suspend (Int) -> PageLayout?) {
        val chosen = text?.takeUnless { it.isEmpty } ?: return
        val pages = chosen.pages.take(MAX_SELECTED_PAGES)
        val layouts = pages.mapNotNull { page -> layoutOf(page)?.let { page to it } }.toMap()
        if (text !== chosen) return
        val first = layouts[chosen.start.page]
        val box = first?.let { layout ->
            chosen.boxesOn(chosen.start.page, layout).takeIf { it.isNotEmpty() }?.let { boxes ->
                val left = boxes.minOf { it.x }
                val top = boxes.minOf { it.y }
                PageBox(
                    left / layout.width,
                    top / layout.height,
                    (boxes.maxOf { it.x + it.width } - left) / layout.width,
                    (boxes.maxOf { it.y + it.height } - top) / layout.height,
                )
            }
        }
        val written = chosen.textIn(layouts)
        passage = if (written.isEmpty()) null else SelectedPassage(pages.first(), pages.last(), written, box)
    }

    /** The picture cut from the picked rectangle, once it was asked for. */
    var picture: ImageRef? by mutableStateOf(null)
        private set
    var problem: String? by mutableStateOf(null)
        private set

    /** The choice of the item that receives the picture, while its dialog is up. */
    var attachment: PictureAttachment? by mutableStateOf(null)
        private set

    /** Whether the last picture cut went into an item. */
    var attached by mutableStateOf(false)
        private set

    fun startAttaching() {
        attachment = picture?.let { PictureAttachment(core, workspaceId, it) }
    }

    fun stopAttaching() {
        attachment = null
    }

    fun finishAttaching() {
        clear()
        attached = true
    }

    fun clear() {
        drawing = null
        withoutText = null
        text = null
        passage = null
        picked = null
        picture = null
        problem = null
        attachment = null
        attached = false
    }

    /** Keeps the rectangle let go on a page as the area to cut. */
    internal fun chooseArea(page: Int, area: PageBox) {
        clear()
        picked = PickedArea(page, area)
    }

    /** Cuts the box that holds the lines of the text chosen, as a picture of the first page. */
    suspend fun cutText() {
        val chosen = passage ?: return
        val box = chosen.firstBox ?: return
        when (
            val result =
                answer("recortar a página") {
                    core.reader.cropRegion(ReaderCropInput(workspaceId, materialId, chosen.firstPage, box))
                }
        ) {
            is Result.Ok -> picture = result.data.ref
            is Result.Fail -> problem = result.error.message
        }
    }

    /** Cuts the picked rectangle and stores it as a picture of the workspace. */
    suspend fun cut() {
        val chosen = picked ?: return cutText()
        when (
            val result =
                answer("recortar a página") {
                    core.reader.cropRegion(ReaderCropInput(workspaceId, materialId, chosen.page, chosen.area))
                }
        ) {
            is Result.Ok -> picture = result.data.ref
            is Result.Fail -> problem = result.error.message
        }
    }
}
