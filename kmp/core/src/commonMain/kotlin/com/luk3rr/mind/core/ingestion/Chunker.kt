/*
 * Filename: ingestion/Chunker.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

import com.luk3rr.mind.core.text.isJsSpace

const val TARGET_CHARS = 1200
const val HARD_MAX_CHARS = 1500
private const val PARAGRAPH_GAP = 2

/** A piece of the text that goes into one `chunk` row. */
data class ChunkDraft(val page: Int?, val section: String?, val text: String)

/** `text.split(/(?<=[.!?])\s+/)`: cut at a run of whitespace that follows a full stop, `!` or `?`. */
private fun sentences(text: String): List<String> {
    val pieces = mutableListOf<String>()
    var start = 0
    var index = 0
    while (index < text.length) {
        if (isJsSpace(text[index]) && index > 0 && text[index - 1] in ".!?") {
            var end = index
            while (end < text.length && isJsSpace(text[end])) end += 1
            pieces += text.substring(start, index)
            start = end
            index = end
        } else {
            index += 1
        }
    }
    pieces += text.substring(start)
    return pieces
}

private fun trimStartJs(text: String) = text.dropWhile { isJsSpace(it) }

private fun trimJsEnds(text: String) = trimStartJs(text).dropLastWhile { isJsSpace(it) }

/** Splits an oversized paragraph at sentence ends, then at whitespace. */
private fun splitLong(paragraph: String, hardMax: Int): List<String> {
    val pieces = mutableListOf<String>()
    var current = ""
    for (original in sentences(paragraph)) {
        var sentence = original
        while (sentence.length > hardMax) {
            var cut = sentence.lastIndexOf(' ', hardMax - 1)
            cut = if (cut > 0) cut else hardMax
            val head = sentence.substring(0, cut)
            sentence = trimStartJs(sentence.substring(cut))
            if (current.isNotEmpty()) {
                pieces += current
                current = ""
            }
            pieces += head
        }
        if (current.isNotEmpty() && current.length + 1 + sentence.length > hardMax) {
            pieces += current
            current = sentence
        } else {
            current = trimJsEnds("$current $sentence")
        }
    }
    if (current.isNotEmpty()) pieces += current
    return pieces
}

/** Splits segments into chunks that never cross a page or a section. */
fun chunkSegments(
    segments: List<Segment>,
    target: Int = TARGET_CHARS,
    hardMax: Int = HARD_MAX_CHARS,
): List<ChunkDraft> {
    val drafts = mutableListOf<ChunkDraft>()
    for (segment in segments) {
        val paragraphs = segment.text.split("\n\n").flatMap {
            if (it.length > hardMax) splitLong(it, hardMax) else listOf(it)
        }
        var current = mutableListOf<String>()
        var size = 0
        for (paragraph in paragraphs) {
            if (current.isNotEmpty() && size + paragraph.length > target) {
                drafts += ChunkDraft(segment.page, segment.section, current.joinToString("\n\n"))
                current = mutableListOf()
                size = 0
            }
            current += paragraph
            size += paragraph.length + PARAGRAPH_GAP
        }
        if (current.isNotEmpty()) drafts += ChunkDraft(segment.page, segment.section, current.joinToString("\n\n"))
    }
    return drafts
}
