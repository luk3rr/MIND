/*
 * Filename: ingestion/TextSegments.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.text.collapseSpaces
import com.luk3rr.mind.core.text.isJsSpace
import com.luk3rr.mind.core.text.trimJs

private const val MAX_HEADING = 6
private const val FENCE = "```"
private const val NEXT_LINE = '\u0085'
private const val LINE_SEPARATOR = ' '
private const val PARAGRAPH_SEPARATOR = ' '

/** A run of paragraphs from one page (PDF) or one section (Markdown and text). */
data class Segment(val text: String, val page: Int? = null, val section: String? = null)

/** What reading a file gave: the text in segments and what is known about the file. */
class Extraction(
    val segments: List<Segment>,
    val pageCount: Int? = null,
    val ocrConfidence: Double? = null,
    val warnings: List<String> = emptyList(),
    val title: String? = null,
)

/** A refusal while reading a file, with the code the person sees. */
class ExtractionException(val code: ErrorCode, message: String, cause: Throwable? = null) :
    Exception(message, cause)

private fun isLineBreak(c: Char) = c == '\n' || c == '\r' || c == '\u000B' || c == '\u000C' ||
    c == NEXT_LINE || c == LINE_SEPARATOR || c == PARAGRAPH_SEPARATOR

/** The lines of a text the way JavaScript's `split(/\r\n|[\n\r\v\f\u0085  ]/)` cuts it. */
internal fun jsLines(content: String): List<String> {
    val lines = mutableListOf<String>()
    val current = StringBuilder()
    var index = 0
    while (index < content.length) {
        val c = content[index]
        if (isLineBreak(c)) {
            lines += current.toString()
            current.clear()
            if (c == '\r' && index + 1 < content.length && content[index + 1] == '\n') index += 1
        } else {
            current.append(c)
        }
        index += 1
    }
    lines += current.toString()
    return lines
}

/** The pieces of [text] between blank lines, as `split(/\n\s*\n/)` cuts it (empty pieces are kept). */
internal fun splitBlankLines(text: String): List<String> {
    val pieces = mutableListOf<String>()
    var start = 0
    var index = 0
    while (index < text.length) {
        if (text[index] != '\n') {
            index += 1
            continue
        }
        var end = index + 1
        while (end < text.length && isJsSpace(text[end])) end += 1
        // The separator ends at the last line break of the whitespace run that follows this one.
        val lastBreak = (end - 1 downTo index + 1).firstOrNull { text[it] == '\n' }
        if (lastBreak == null) {
            index += 1
        } else {
            pieces += text.substring(start, index)
            start = lastBreak + 1
            index = start
        }
    }
    pieces += text.substring(start)
    return pieces
}

private fun paragraphsOf(text: String): String = splitBlankLines(text)
    .filter { trimJs(it).isNotEmpty() }
    .joinToString("\n\n") { collapseSpaces(it) }

/** The title of a Markdown heading line (`#` to `######`, a space, the title, optional closing `#`s), or `null`. */
internal fun headingOf(line: String): Pair<Int, String>? {
    val hashes = line.takeWhile { it == '#' }.length
    if (hashes !in 1..MAX_HEADING || hashes >= line.length || !isJsSpace(line[hashes])) return null
    var rest = line.substring(hashes)
    rest = rest.dropWhile { isJsSpace(it) }
    rest = rest.dropLastWhile { isJsSpace(it) }.dropLastWhile { it == '#' }.dropLastWhile { isJsSpace(it) }
    return hashes to rest
}

private class Sections {
    val segments = mutableListOf<Segment>()
    val stack = mutableListOf<Pair<Int, String>>()
    val buffer = mutableListOf<String>()

    fun flush() {
        val text = trimJs(buffer.joinToString("\n"))
        buffer.clear()
        if (text.isNotEmpty()) {
            segments += Segment(paragraphsOf(text), null, stack.joinToString(" > ") { it.second }.ifEmpty { null })
        }
    }

    fun open(level: Int, title: String) {
        flush()
        while (stack.isNotEmpty() && stack.last().first >= level) stack.removeLast()
        stack += level to title
    }
}

/** Splits Markdown (or plain text) into sections with their heading path. */
fun markdownSegments(content: String, isMarkdown: Boolean = true): List<Segment> {
    val sections = Sections()
    var inFence = false
    val lines = jsLines(content).let { if (it.last().isEmpty()) it.dropLast(1) else it }
    for (line in lines) {
        if (isMarkdown && line.dropWhile { isJsSpace(it) }.startsWith(FENCE)) inFence = !inFence
        val heading = if (inFence || !isMarkdown) null else headingOf(line)
        if (heading == null) sections.buffer += line else sections.open(heading.first, heading.second)
    }
    sections.flush()
    return sections.segments
}

/** Markdown (split by headings) and plain text, read from UTF-8 bytes. */
fun extractText(bytes: ByteArray, markdown: Boolean, progress: (Double, String) -> Unit = { _, _ -> }): Extraction {
    val decoded = try {
        bytes.decodeToString(throwOnInvalidSequence = true)
    } catch (_: CharacterCodingException) {
        throw ExtractionException(ErrorCode.EXTRACTION_FAILED, "O arquivo não está em UTF-8.")
    }
    // The decoder drops one byte order mark and the text drops another one, as in the TypeScript core.
    val content = decoded.removePrefix("").removePrefix("﻿")
    val segments = markdownSegments(content, markdown)
    progress(1.0, "texto lido")
    if (segments.isEmpty()) throw ExtractionException(ErrorCode.EXTRACTION_FAILED, "O arquivo não tem texto.")
    return Extraction(segments)
}
