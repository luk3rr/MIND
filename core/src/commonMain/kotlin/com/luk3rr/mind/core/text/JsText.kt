/*
 * Filename: core/src/commonMain/kotlin/com/luk3rr/mind/core/text/JsText.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.text

/** The characters `\s` matches in JavaScript: the ASCII spaces, the no-break and Unicode spaces and the BOM. */
internal fun isJsSpace(c: Char): Boolean = when (c) {
    ' ', '\t', '\n', '\u000B', '\u000C', '\r', ' ', ' ', ' ', ' ', ' ', ' ',
    '　', '﻿',
    -> true

    else -> c in ' '..' '
}

/** Like `text.split(/\s+/).filter(Boolean).join(" ")`: runs of spaces become one, and the ends are trimmed. */
fun collapseSpaces(text: String): String = buildString {
    var pendingSpace = false
    for (char in text) {
        if (isJsSpace(char)) {
            pendingSpace = isNotEmpty()
        } else {
            if (pendingSpace) append(' ')
            pendingSpace = false
            append(char)
        }
    }
}

/** Like `text.trim()` of JavaScript: removes the characters `\s` matches from both ends. */
fun trimJs(text: String): String {
    var start = 0
    var end = text.length
    while (start < end && isJsSpace(text[start])) start++
    while (end > start && isJsSpace(text[end - 1])) end--
    return text.substring(start, end)
}

/** A tag as it is kept, whether it is of a material or of a task: in capitals, its spaces collapsed. */
fun capitalTag(typed: String): String = collapseSpaces(typed).uppercase()
