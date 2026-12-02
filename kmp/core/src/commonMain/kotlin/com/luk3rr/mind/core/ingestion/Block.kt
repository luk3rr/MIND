/*
 * Filename: ingestion/Block.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

import com.luk3rr.mind.core.text.collapseSpaces
import com.luk3rr.mind.core.text.trimJs

/** A piece of a structured document, in reading order. */
sealed interface Block {
    data class Heading(val level: Int, val text: String) : Block

    data class Text(val text: String) : Block
}

/** A text with its runs of spaces as one space and none at the ends. */
fun squeeze(text: String): String = collapseSpaces(text)

/** A table row as " | " separated cells, without empty or repeated cells; `null` when nothing is left. */
fun rowText(cells: List<String>): String? =
    cells.filter { it.isNotEmpty() }.distinct().joinToString(" | ").ifEmpty { null }

/** Turns blocks into segments: headings open sections, text accumulates under them. */
fun blocksToSegments(blocks: List<Block>): List<Segment> {
    val segments = mutableListOf<Segment>()
    val stack = mutableListOf<Block.Heading>()
    val buffer = mutableListOf<String>()

    fun flush() {
        val text = trimJs(buffer.filter { trimJs(it).isNotEmpty() }.joinToString("\n\n"))
        buffer.clear()
        if (text.isNotEmpty()) {
            segments += Segment(text, section = stack.joinToString(" > ") { it.text }.ifEmpty { null })
        }
    }

    for (block in blocks) {
        when (block) {
            is Block.Heading -> {
                flush()
                while (stack.isNotEmpty() && stack.last().level >= block.level) stack.removeAt(stack.lastIndex)
                stack += block
            }

            is Block.Text -> buffer += block.text
        }
    }
    flush()
    return segments
}
