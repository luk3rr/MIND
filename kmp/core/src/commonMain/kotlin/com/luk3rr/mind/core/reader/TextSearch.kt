/*
 * Filename: TextSearch.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reader

import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.TextLine
import com.luk3rr.mind.core.text.isJsSpace
import com.luk3rr.mind.core.workspaces.TextNormalizer

/** How many words of a quote are looked for when the whole quote is not on the page. */
private val SHORTER_QUOTES = listOf(12, 6, 3)

private val COMBINING = Regex("\\p{M}")

/** Lower case without accents, so "FUNCAO" finds "função". */
internal fun fold(text: String, normalizer: TextNormalizer): String =
    normalizer.nfd(text).replace(COMBINING, "").lowercase()

private fun union(boxes: List<PageBox>): PageBox {
    val x = boxes.minOf { it.x }
    val y = boxes.minOf { it.y }
    return PageBox(x, y, boxes.maxOf { it.x + it.width } - x, boxes.maxOf { it.y + it.height } - y)
}

/** The text of a page as one string with single spaces, remembering which glyph gave each character. */
private class Flattened(glyphs: List<Glyph>, normalizer: TextNormalizer) {
    val text = StringBuilder()
    val source = mutableListOf<Int>()

    init {
        var spaced = true
        glyphs.forEachIndexed { index, glyph ->
            for (part in fold(glyph.ch, normalizer)) {
                val space = isJsSpace(part)
                if (space && spaced) continue
                text.append(if (space) ' ' else part)
                source += index
                spaced = space
            }
        }
    }
}

private fun needleOf(query: String, normalizer: TextNormalizer): String = buildString {
    for (part in fold(query, normalizer)) {
        if (!isJsSpace(part)) {
            append(part)
        } else if (isNotEmpty() && last() != ' ') {
            append(' ')
        }
    }
}.trimEnd()

/**
 * Every occurrence of [query] in the glyphs, ignoring case, accents and the kind of whitespace. Each occurrence is a
 * list of boxes, one per text line it spans.
 */
internal fun findOccurrences(glyphs: List<Glyph>, query: String, normalizer: TextNormalizer): List<List<PageBox>> {
    val needle = needleOf(query, normalizer)
    if (needle.isEmpty()) return emptyList()
    val flat = Flattened(glyphs, normalizer)
    val haystack = flat.text.toString()
    return generateSequence(haystack.indexOf(needle)) { haystack.indexOf(needle, it + needle.length) }
        .takeWhile { it >= 0 }
        .map { at -> glyphs.subList(flat.source[at], flat.source[at + needle.length - 1] + 1) }
        .map { span -> span.filter { it.box != null }.groupBy { it.line }.values.map { line -> boxOf(line) } }
        .filter { it.isNotEmpty() }
        .toList()
}

private fun boxOf(glyphs: List<Glyph>) = union(glyphs.mapNotNull { it.box })

/**
 * Where a quoted passage sits among the glyphs: the first occurrence of the whole quote, or else of its first twelve,
 * six or three words. Nothing is returned when none of them is found.
 */
internal fun locateQuote(glyphs: List<Glyph>, quote: String, normalizer: TextNormalizer): List<PageBox> {
    val words = quote.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return (listOf(words.size) + SHORTER_QUOTES)
        .filter { it in 1..words.size }
        .firstNotNullOfOrNull { findOccurrences(glyphs, words.take(it).joinToString(" "), normalizer).firstOrNull() }
        .orEmpty()
}

/** The lines of text of a page with their boxes; lines of spaces only are left out. */
internal fun textLines(glyphs: List<Glyph>): List<TextLine> = glyphs.groupBy { it.line }.values.mapNotNull { line ->
    val text = line.joinToString("") { it.ch }.trimEnd()
    if (text.isBlank() || line.all { it.box == null }) {
        null
    } else {
        val box = boxOf(line)
        TextLine(text, box.x, box.y, box.width, box.height)
    }
}
