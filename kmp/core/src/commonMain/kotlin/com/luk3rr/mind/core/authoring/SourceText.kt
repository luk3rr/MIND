/*
 * Filename: authoring/SourceText.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.authoring

import com.luk3rr.mind.core.text.isJsSpace
import com.luk3rr.mind.core.workspaces.TextNormalizer

/** Quotes shorter than this (after normalizing) are not placed by their beginning. */
internal const val MIN_QUOTE_CHARS = 15

private val QUOTES: Map<Int, String> = buildMap {
    listOf(0x2018, 0x2019, 0x201a, 0x201b).forEach { put(it, "'") }
    listOf(0x201c, 0x201d, 0x201e, 0x00ab, 0x00bb).forEach { put(it, "\"") }
    listOf(0x2010, 0x2011, 0x2012, 0x2013, 0x2014, 0x2212).forEach { put(it, "-") }
}

// Soft hyphen, zero-width characters and BOM carry no text.
private val IGNORED = setOf(0x00ad, 0x200b, 0x200c, 0x200d, 0xfeff)

/** The text as a list of code points, each as a string (a lone surrogate stays alone), like `for (c of text)`. */
private fun codePoints(text: String): List<String> {
    val out = mutableListOf<String>()
    var index = 0
    while (index < text.length) {
        val pair = text[index].isHighSurrogate() && index + 1 < text.length && text[index + 1].isLowSurrogate()
        val size = if (pair) 2 else 1
        out += text.substring(index, index + size)
        index += size
    }
    return out
}

private const val SUPPLEMENTARY_BASE = 0x10000
private const val HIGH_SURROGATE_BASE = 0xD800
private const val LOW_SURROGATE_BASE = 0xDC00
private const val SURROGATE_BITS = 10

private fun codeOf(point: String): Int = if (point.length == 2) {
    SUPPLEMENTARY_BASE + ((point[0].code - HIGH_SURROGATE_BASE) shl SURROGATE_BITS) +
        (point[1].code - LOW_SURROGATE_BASE)
} else {
    point[0].code
}

/** Python's `str.casefold` for the characters that matter here. */
private fun foldCase(piece: String) = if (piece == "ß") "ss" else piece.lowercase()

/**
 * Normalizes text for comparison, as the TypeScript core does: ligatures expanded (NFKC), typographic quotes and
 * dashes made ASCII, invisible characters dropped, whitespace runs collapsed to one space and case folded.
 */
internal fun normalizeForQuote(text: String, normalizer: TextNormalizer): String = buildString {
    var pendingSpace = false
    for (original in codePoints(text)) {
        val code = codeOf(original)
        if (code in IGNORED) continue
        for (piece in codePoints(normalizer.nfkc(QUOTES[code] ?: original))) {
            if (piece.length == 1 && isJsSpace(piece[0])) {
                pendingSpace = isNotEmpty()
                continue
            }
            if (pendingSpace) append(' ')
            pendingSpace = false
            append(foldCase(piece))
        }
    }
}
