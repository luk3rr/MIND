/*
 * Filename: TextSelection.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.contract.LayoutLine
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageLayout
import kotlin.math.abs

/** How much a point of distance across lines weighs against one along them when two lines are candidates. */
private const val ACROSS_WEIGHT = 100.0

/** The most pages one selection reads text from. */
internal const val MAX_SELECTED_PAGES = 40

/** A place between two characters of the text of the pages: the page, the line of its layout and the offset in it. */
internal data class TextPos(val page: Int, val line: Int, val offset: Int) : Comparable<TextPos> {
    override fun compareTo(other: TextPos) = compareValuesBy(this, other, TextPos::page, TextPos::line, TextPos::offset)
}

/** What lies between [anchor], where the pointer went down, and [focus], where it is now, in the order of reading. */
internal data class TextSelection(val anchor: TextPos, val focus: TextPos) {
    val start: TextPos get() = minOf(anchor, focus)
    val end: TextPos get() = maxOf(anchor, focus)
    val isEmpty: Boolean get() = anchor == focus
    val pages: IntRange get() = start.page..end.page

    /** The same anchor with the focus moved to [place]. */
    fun extendedTo(place: TextPos) = copy(focus = place)

    /** The part of line [index] of [page] that is selected, as offsets in the line, or `null` when none of it is. */
    fun rangeIn(page: Int, index: Int, line: LayoutLine): IntRange? {
        val from = TextPos(page, index, 0)
        val to = TextPos(page, index, line.text.length)
        if (end <= from || start >= to) return null
        val first = if (start > from) start.offset else 0
        val last = if (end < to) end.offset else line.text.length
        return if (first < last) first until last else null
    }

    /** The boxes to paint on [page], one for each line that has some of the selection, in points of the page. */
    fun boxesOn(page: Int, layout: PageLayout): List<PageBox> = layout.lines.mapIndexedNotNull { index, line ->
        rangeIn(page, index, line)?.let {
            val left = line.edges[it.first]
            PageBox(left, line.y, line.edges[it.last + 1] - left, line.height)
        }
    }

    /** The selected text of the pages in [layouts], the lines and the pages joined by single spaces. */
    fun textIn(layouts: Map<Int, PageLayout>): String = buildList {
        for (page in pages) {
            layouts[page]?.lines?.forEachIndexed { index, line ->
                rangeIn(page, index, line)?.let { add(line.text.substring(it.first, it.last + 1).trim()) }
            }
        }
    }.filter { it.isNotEmpty() }.joinToString(" ")
}

/** How far a point is from a line, across it (vertical) and along it (horizontal), both in points. */
private fun across(line: LayoutLine, y: Double) = maxOf(0.0, line.y - y, y - (line.y + line.height))

private fun along(line: LayoutLine, x: Double) = maxOf(0.0, line.edges.first() - x, x - line.edges.last())

/** The border of the line closest to [x]. */
private fun offsetAt(line: LayoutLine, x: Double): Int {
    var low = 0
    var high = line.edges.size - 1
    while (low < high) {
        val middle = (low + high) / 2
        if (line.edges[middle] < x) low = middle + 1 else high = middle
    }
    val before = (low - 1).coerceAtLeast(0)
    return if (abs(line.edges[before] - x) <= abs(line.edges[low] - x)) before else low
}

/**
 * The place of the text closest to a point of the page, given in points; `null` when the page has no text. The line is
 * the one that holds the point or else the nearest across, and among lines at the same height (columns) the nearest
 * along; the place is the border of its characters closest to the point.
 */
internal fun placeAt(layout: PageLayout, page: Int, x: Double, y: Double): TextPos? {
    val line = layout.lines.withIndex().minByOrNull { (_, line) -> across(line, y) * ACROSS_WEIGHT + along(line, x) }
        ?: return null
    return TextPos(page, line.index, offsetAt(line.value, x))
}

private fun kindOf(ch: Char) = when {
    ch.isLetterOrDigit() -> 1
    ch.isWhitespace() -> 0
    else -> 2
}

/** The word at a place (or the run of the same kind of symbols); nothing is selected over a space. */
internal fun wordAt(layout: PageLayout, place: TextPos): TextSelection {
    val text = layout.lines.getOrNull(place.line)?.text.orEmpty()
    if (text.isEmpty()) return TextSelection(place, place)
    var at = place.offset.coerceAtMost(text.length - 1)
    if (kindOf(text[at]) == 0 && at > 0 && kindOf(text[at - 1]) != 0) at -= 1
    val kind = kindOf(text[at])
    if (kind == 0) return TextSelection(place, place)
    var first = at
    var last = at
    while (first > 0 && kindOf(text[first - 1]) == kind) first -= 1
    while (last + 1 < text.length && kindOf(text[last + 1]) == kind) last += 1
    return TextSelection(place.copy(offset = first), place.copy(offset = last + 1))
}

/** The whole line at a place. */
internal fun lineAt(layout: PageLayout, place: TextPos): TextSelection {
    val length = layout.lines.getOrNull(place.line)?.text?.length ?: 0
    return TextSelection(place.copy(offset = 0), place.copy(offset = length))
}
