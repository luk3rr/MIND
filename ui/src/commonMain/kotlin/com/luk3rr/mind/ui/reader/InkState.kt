/*
 * Filename: InkState.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.ink.InkMark
import com.luk3rr.mind.core.ink.InkShape
import kotlin.math.hypot
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Points of a stroke closer than this, in points of the page, add nothing to it. */
private const val CLOSEST_POINTS = 0.6f

/** A shape smaller than this both ways was a tap, not a drag. */
private const val SMALLEST_SHAPE = 3f

private val OLDEST_FIRST = compareBy<InkMark>({ it.createdAt }, { it.uid })

/** The marks selected, all on one page. */
data class InkSelection(val page: Int, val uids: Set<String>)

/** What the pointer that is down is doing. */
private sealed interface Gesture {
    val page: Int

    class Draw(override val page: Int) : Gesture

    class Erase(override val page: Int, var last: InkPoint) : Gesture

    /** Looking for marks inside a box. */
    class Area(override val page: Int, val from: InkPoint) : Gesture

    class Move(override val page: Int, val from: InkPoint, val marks: List<InkMark>) : Gesture

    class Resize(override val page: Int, val handle: InkHandle, val box: InkBox, val marks: List<InkMark>) : Gesture
}

/**
 * The drawing over the open document: the marks of each page, what the pointer is doing to them, the selection and the
 * history. It knows nothing of screens: positions come in points of the page. What changes is given to [persist].
 */
@Suppress("TooManyFunctions") // one function for each thing done to the marks
class InkState(
    val settings: InkSettings = InkSettings(),
    private val now: () -> String = { Clock.System.now().toString() },
    private val persist: (List<InkMark>) -> Unit = {},
) {
    /** Whether the pen and the mouse draw; otherwise they move around the document. */
    var writing by mutableStateOf(false)
        private set
    private val pages = mutableStateMapOf<Int, List<InkMark>>()

    /** The marks as the pointer is changing them, before it is lifted: these replace the ones of the same uid. */
    private val preview = mutableStateMapOf<String, InkMark>()

    /** The marks that vanish by themselves; they are never saved. */
    val temporary = mutableStateListOf<InkMark>()

    /** How much is left of each temporary mark that is going away, from 1 to 0. */
    val fading = mutableStateMapOf<String, Float>()

    /** Whether the document may be drawn on: not in a data folder that is only read. */
    var allowed by mutableStateOf(true)

    /** The mark being drawn. */
    var draft: InkMark? by mutableStateOf(null)
        private set

    /** The box being dragged to select what is inside it. */
    var area: Pair<Int, InkBox>? by mutableStateOf(null)
        private set

    var selection: InkSelection? by mutableStateOf(null)
        private set

    private val history = InkHistory()
    private var changes by mutableStateOf(0)
    private var gesture: Gesture? = null

    val canUndo: Boolean get() = changes >= 0 && history.canUndo
    val canRedo: Boolean get() = changes >= 0 && history.canRedo

    fun toggleWriting() = write(!writing)

    fun write(on: Boolean) {
        writing = on && allowed
        if (!writing) {
            cancel()
            selection = null
        }
    }

    fun choose(tool: InkTool) {
        cancel()
        if (tool != InkTool.SELECT) selection = null
        settings.tool = tool
    }

    /** The marks of the document as they are kept; also what arrived from another device. */
    fun load(marks: List<InkMark>) {
        pages.clear()
        marks.groupBy { it.page }.forEach { (page, own) -> pages[page] = own.sortedWith(OLDEST_FIRST) }
        selection = selection?.let { chosen ->
            val left = chosen.uids.filter { uid -> marks.any { it.uid == uid } }.toSet()
            if (left.isEmpty()) null else chosen.copy(uids = left)
        }
    }

    /** What is painted on a page, the lowest first. */
    fun visible(page: Int): List<InkMark> {
        val own = pages[page].orEmpty().mapNotNull { mark -> (preview[mark.uid] ?: mark).takeUnless { it.deleted } }
        return own + temporary.filter { it.page == page } + listOfNotNull(draft?.takeIf { it.page == page })
    }

    /** The box around the selection, on its page. */
    fun selectionBox(): InkBox? {
        val chosen = selection ?: return null
        return visible(chosen.page).filter { it.uid in chosen.uids }.map { it.shape.bounds() }
            .reduceOrNull(InkBox::union)
    }

    /** The pointer went down at [at]; [erase] is the pen button, its eraser end or the right button of the mouse. */
    fun start(page: Int, at: InkPoint, erase: Boolean, reach: Float) {
        cancel()
        val tool = settings.tool
        gesture = when {
            erase || tool == InkTool.ERASER -> Gesture.Erase(page, at).also { eraseAt(page, at, reach) }
            tool == InkTool.SELECT -> startSelecting(page, at, reach)
            else -> startDrawing(page, at, tool)
        }
    }

    fun move(at: InkPoint, reach: Float) {
        when (val current = gesture) {
            is Gesture.Draw -> extend(at)

            is Gesture.Erase -> {
                // The pointer jumps between events: the whole way it went is erased.
                val length = hypot(at.x - current.last.x, at.y - current.last.y)
                val steps = (length / reach.coerceAtLeast(1f)).toInt() + 1
                for (step in 1..steps) {
                    val part = step.toFloat() / steps
                    eraseAt(
                        current.page,
                        InkPoint(
                            current.last.x + (at.x - current.last.x) * part,
                            current.last.y + (at.y - current.last.y) * part,
                        ),
                        reach,
                    )
                }
                current.last = at
            }

            is Gesture.Area -> area = current.page to InkBox.of(current.from, at)

            is Gesture.Move -> reshape(current.marks) { it.movedBy(at.x - current.from.x, at.y - current.from.y) }

            is Gesture.Resize -> {
                val to = current.handle.drag(current.box, at, SMALLEST_SHAPE)
                reshape(current.marks) { it.resized(current.box, to) }
            }

            null -> Unit
        }
    }

    /** The pointer was lifted: what it did is kept. */
    fun finish() {
        when (val current = gesture) {
            is Gesture.Draw -> keep(current.page)

            is Gesture.Erase, is Gesture.Move, is Gesture.Resize -> commitPreview(current.page)

            is Gesture.Area -> {
                val box = area?.second
                val inside = visible(current.page)
                    .filter { mark -> mark !in temporary && box != null && box.contains(mark.shape.bounds()) }
                selection = inside.map { it.uid }.toSet().takeIf { it.isNotEmpty() }
                    ?.let { InkSelection(current.page, it) }
                area = null
            }

            null -> Unit
        }
        gesture = null
    }

    /** Gives up what the pointer was doing. */
    fun cancel() {
        gesture = null
        draft = null
        area = null
        preview.clear()
    }

    fun deleteSelection() {
        val chosen = selection ?: return
        val marks = pages[chosen.page].orEmpty().filter { it.uid in chosen.uids }
        selection = null
        commit(InkChange(marks, marks.map { it.copy(deleted = true) }))
    }

    fun clearPage(page: Int) {
        cancel()
        selection = null
        temporary.removeAll { it.page == page }
        val marks = pages[page].orEmpty()
        commit(InkChange(marks, marks.map { it.copy(deleted = true) }))
    }

    fun clearSelection() {
        selection = null
    }

    fun undo() = step(history.undo())

    fun redo() = step(history.redo())

    fun expire(uid: String) {
        temporary.removeAll { it.uid == uid }
        fading.remove(uid)
    }

    private fun step(marks: List<InkMark>?) {
        if (marks == null) return
        cancel()
        selection = null
        apply(marks)
        changes += 1
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun startDrawing(page: Int, at: InkPoint, tool: InkTool): Gesture {
        val kind = checkNotNull(tool.kind)
        val style = settings.style(tool.styleGroup())
        val points = listOf(at.x, at.y) + if (kind.isShape) listOf(at.x, at.y) else emptyList()
        draft = InkMark(
            Uuid.random().toString(),
            page,
            InkShape(kind, style.color, style.width, style.alpha, style.glow, points),
            now(),
        )
        return Gesture.Draw(page)
    }

    private fun extend(at: InkPoint) {
        val mark = draft ?: return
        val points = mark.shape.points
        val next = if (mark.shape.kind.isShape) {
            listOf(points[0], points[1], at.x, at.y)
        } else {
            val far = hypot(at.x - points[points.size - 2], at.y - points[points.size - 1]) >= CLOSEST_POINTS
            if (far) points + at.x + at.y else return
        }
        draft = mark.copy(shape = mark.shape.copy(points = next))
    }

    private fun keep(page: Int) {
        val mark = draft ?: return
        draft = null
        val box = mark.shape.bounds()
        if (mark.shape.kind.isShape && box.width < SMALLEST_SHAPE && box.height < SMALLEST_SHAPE) return
        if (settings.temporary) {
            temporary += mark.copy(page = page)
        } else {
            commit(InkChange(listOf(mark.copy(deleted = true)), listOf(mark)))
        }
    }

    private fun startSelecting(page: Int, at: InkPoint, reach: Float): Gesture =
        holdSelection(page, at, reach) ?: pickAt(page, at, reach)

    /** A grip of the selection resizes it and a press inside it moves it. */
    private fun holdSelection(page: Int, at: InkPoint, reach: Float): Gesture? {
        val chosen = selection?.takeIf { it.page == page }
        val box = chosen?.let { selectionBox() }
        if (chosen == null || box == null) return null
        val marks = pages[page].orEmpty().filter { it.uid in chosen.uids }
        val grip = InkHandle.ALL
            .minBy { handle -> handle.at(box).let { hypot(it.x - at.x, it.y - at.y) } }
            .takeIf { handle -> handle.at(box).let { hypot(it.x - at.x, it.y - at.y) <= reach } }
        return when {
            grip != null -> Gesture.Resize(page, grip, box, marks)
            box.contains(at, reach) -> Gesture.Move(page, at, marks)
            else -> null
        }
    }

    /** Selects the mark touched, to be moved at once; with none, a box is dragged. */
    private fun pickAt(page: Int, at: InkPoint, reach: Float): Gesture {
        val hit = pages[page].orEmpty().lastOrNull { it.shape.touches(at, reach) }
        selection = hit?.let { InkSelection(page, setOf(it.uid)) }
        return if (hit == null) Gesture.Area(page, at) else Gesture.Move(page, at, listOf(hit))
    }

    private fun eraseAt(page: Int, at: InkPoint, reach: Float) {
        pages[page].orEmpty()
            .filter { it.uid !in preview && it.shape.touches(at, reach) }
            .forEach { preview[it.uid] = it.copy(deleted = true) }
        temporary.removeAll { it.page == page && it.shape.touches(at, reach) }
    }

    private fun reshape(marks: List<InkMark>, change: (InkShape) -> InkShape) {
        marks.forEach { preview[it.uid] = it.copy(shape = change(it.shape)) }
    }

    private fun commitPreview(page: Int) {
        val before = pages[page].orEmpty().filter { mark -> preview[mark.uid].let { it != null && it != mark } }
        val after = before.map { preview.getValue(it.uid) }
        preview.clear()
        commit(InkChange(before, after))
    }

    private fun commit(change: InkChange) {
        if (change.after.isEmpty()) return
        history.record(change)
        apply(change.after)
        changes += 1
    }

    private fun apply(marks: List<InkMark>) {
        marks.groupBy { it.page }.forEach { (page, own) ->
            val uids = own.map { it.uid }.toSet()
            pages[page] = (pages[page].orEmpty().filterNot { it.uid in uids } + own.filterNot { it.deleted })
                .sortedWith(OLDEST_FIRST)
        }
        persist(marks)
    }
}
