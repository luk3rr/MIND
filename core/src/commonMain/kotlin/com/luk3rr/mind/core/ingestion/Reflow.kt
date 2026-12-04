/*
 * Filename: ingestion/Reflow.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

import com.luk3rr.mind.core.text.trimJs

private val PARAGRAPH_END = Regex("[.!?:;]$")
private val HYPHEN_BREAK = Regex("([\\p{L}\\p{N}_])-\n([\\p{L}\\p{N}_])")
private const val SHORT_LINE = 0.7
private const val LINES_FOR_A_TYPICAL_LENGTH = 3

private fun median(values: List<Int>): Double {
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle].toDouble() else (sorted[middle - 1] + sorted[middle]) / 2.0
}

/** The paragraphs of one block of lines: a short line that ends a sentence closes the paragraph. */
private fun paragraphsOfBlock(lines: List<String>): List<String> {
    val typical = if (lines.size >= LINES_FOR_A_TYPICAL_LENGTH) median(lines.map { it.length }) else 0.0
    val paragraphs = mutableListOf<String>()
    var current = lines.first()
    lines.zipWithNext { previous, line ->
        val shortEnd = typical > 0 && previous.length < SHORT_LINE * typical
        current = if (shortEnd && PARAGRAPH_END.containsMatchIn(previous)) {
            paragraphs += current
            line
        } else {
            "$current $line"
        }
    }
    paragraphs += current
    return paragraphs
}

/** Rebuilds paragraphs from line-broken text; paragraphs are separated by a blank line. */
fun reflowParagraphs(raw: String): String = raw.replace("\r\n", "\n")
    .replace(HYPHEN_BREAK, "$1$2")
    .let(::splitBlankLines)
    .flatMap { block ->
        val lines = block.split('\n').map(::trimJs).filter { it.isNotEmpty() }
        if (lines.isEmpty()) emptyList() else paragraphsOfBlock(lines)
    }
    .joinToString("\n\n")
