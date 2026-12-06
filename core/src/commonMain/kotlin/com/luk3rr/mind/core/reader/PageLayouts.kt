/*
 * Filename: PageLayouts.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reader

import com.luk3rr.mind.core.contract.LayoutLine
import com.luk3rr.mind.core.contract.PageBox

/** One character of a line with the horizontal span it takes; the glyphs of a space take the gap around them. */
private class Placed(val ch: Char, var left: Double, var right: Double, val boxed: Boolean)

/** The characters of a glyph, each with its box; characters of one glyph (a ligature) share the width of its box. */
private fun placed(line: List<Glyph>): List<Placed> {
    val result = mutableListOf<Placed>()
    var index = 0
    while (index < line.size) {
        val glyph = line[index]
        val box = glyph.box
        if (box == null) {
            glyph.ch.forEach { result += Placed(it, Double.NaN, Double.NaN, false) }
            index += 1
            continue
        }
        // Glyphs that came from one drawn symbol (a ligature taken apart) have the same box and split it.
        var end = index
        while (end + 1 < line.size && line[end + 1].box == box) end += 1
        val chars = line.subList(index, end + 1).flatMap { it.ch.toList() }
        val step = box.width / chars.size
        chars.forEachIndexed { at, ch -> result += Placed(ch, box.x + step * at, box.x + step * (at + 1), true) }
        index = end + 1
    }
    return result
}

/** Gives the characters without a box (spaces) the gap between the ones around them. */
private fun fillGaps(chars: List<Placed>) {
    var lastRight = Double.NaN
    chars.forEachIndexed { at, char ->
        if (char.boxed) {
            lastRight = char.right
        } else {
            val next = chars.drop(at + 1).firstOrNull { it.boxed }
            val from = if (lastRight.isNaN()) next?.left ?: 0.0 else lastRight
            char.left = from
            char.right = maxOf(from, next?.left ?: from)
        }
    }
}

private fun union(boxes: List<PageBox>): PageBox {
    val x = boxes.minOf { it.x }
    val y = boxes.minOf { it.y }
    return PageBox(x, y, boxes.maxOf { it.x + it.width } - x, boxes.maxOf { it.y + it.height } - y)
}

/**
 * The lines of a page with the place of every character, for choosing text with the pointer. A line is the characters
 * the glyphs call one line; lines with no visible character are left out and trailing spaces are cut.
 */
internal fun pageLayout(glyphs: List<Glyph>): List<LayoutLine> = glyphs.groupBy { it.line }.values.mapNotNull { line ->
    val boxes = line.mapNotNull { it.box }
    val chars = placed(line)
    fillGaps(chars)
    val kept = chars.dropLastWhile { it.ch.isWhitespace() }
    if (boxes.isEmpty() || kept.all { it.ch.isWhitespace() }) {
        null
    } else {
        val box = union(boxes)
        val edges = ArrayList<Double>(kept.size + 1)
        kept.forEach { edges += maxOf(it.left, edges.lastOrNull() ?: it.left) }
        edges += maxOf(kept.last().right, edges.last())
        LayoutLine(kept.joinToString("") { it.ch.toString() }, edges, box.y, box.height)
    }
}
