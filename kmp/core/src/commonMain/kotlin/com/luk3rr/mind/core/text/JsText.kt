/*
 * Filename: core/src/commonMain/kotlin/com/luk3rr/mind/core/text/JsText.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.text

/** The characters `\s` matches in JavaScript: the ASCII spaces, the no-break and Unicode spaces and the BOM. */
private fun isJsSpace(c: Char): Boolean = when (c) {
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
