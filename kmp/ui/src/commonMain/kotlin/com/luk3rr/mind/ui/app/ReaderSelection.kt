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
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.contract.ReaderCropInput
import com.luk3rr.mind.core.contract.ReaderPageInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TextLine

/** A smaller rectangle than this, in fractions of the page, is a click and not a selection. */
private const val SMALLEST = 0.005

/** A rectangle chosen on a page, in fractions of it, and the lines of text it touches. */
data class PickedArea(val page: Int, val area: PageBox, val text: String)

/** The rectangle between two points given in fractions of a page, or `null` when it is too small to mean something. */
internal fun areaBetween(x0: Double, y0: Double, x1: Double, y1: Double): PageBox? {
    val left = minOf(x0, x1).coerceIn(0.0, 1.0)
    val top = minOf(y0, y1).coerceIn(0.0, 1.0)
    val width = maxOf(x0, x1).coerceIn(0.0, 1.0) - left
    val height = maxOf(y0, y1).coerceIn(0.0, 1.0) - top
    return PageBox(left, top, width, height).takeIf { width > SMALLEST && height > SMALLEST }
}

/** The lines whose middle is inside the rectangle (in points) and that reach into it, as one passage. */
internal fun passageIn(lines: List<TextLine>, box: PageBox): String = lines.filter {
    val middle = it.y + it.height / 2
    middle >= box.y && middle <= box.y + box.height && it.x < box.x + box.width && it.x + it.width > box.x
}.joinToString(" ") { it.text.trim() }

/** What the person marks on the pages of the reader: a passage to make a card of, or a part to cut as a picture. */
class ReaderSelection(private val core: CoreApi, private val workspaceId: Int, private val materialId: Int) {
    /** Whether dragging over a page selects. */
    var active by mutableStateOf(false)
        private set
    var picked: PickedArea? by mutableStateOf(null)
        private set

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

    fun toggle() {
        active = !active
        clear()
    }

    fun clear() {
        picked = null
        picture = null
        problem = null
        attachment = null
        attached = false
    }

    suspend fun choose(page: Int, area: PageBox, size: PageSize) {
        clear()
        val points = PageBox(
            area.x * size.width,
            area.y * size.height,
            area.width * size.width,
            area.height * size.height,
        )
        val read = core.reader.text(ReaderPageInput(workspaceId, materialId, page))
        problem = (read as? Result.Fail)?.error?.message
        picked = PickedArea(page, area, (read as? Result.Ok)?.data?.let { passageIn(it.lines, points) }.orEmpty())
    }

    /** Cuts the picked rectangle and stores it as a picture of the workspace. */
    suspend fun cut() {
        val chosen = picked ?: return
        when (val result = core.reader.cropRegion(ReaderCropInput(workspaceId, materialId, chosen.page, chosen.area))) {
            is Result.Ok -> picture = result.data.ref
            is Result.Fail -> problem = result.error.message
        }
    }
}
