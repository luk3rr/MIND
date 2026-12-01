/*
 * Filename: importing/CsvReader.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("CyclomaticComplexMethod", "ComplexCondition") // a character-level reader of a text format

package com.luk3rr.mind.core.importing

private const val PREVIEW_ROWS = 10
private const val MIN_AVERAGE_FIELDS = 1.99
private val DELIMITERS = listOf(';', ',', '\t')

/** How the lines end: the guess Papa Parse makes from the first line break it finds. */
private fun guessNewline(text: String): String {
    val firstCr = text.indexOf('\r')
    val firstLf = text.indexOf('\n')
    return when {
        firstCr < 0 -> "\n"

        firstLf in 0 until firstCr -> "\n"

        else -> {
            val parts = text.split('\r')
            val withLf = parts.drop(1).count { it.startsWith('\n') }
            if (withLf >= parts.size / 2.0) "\r\n" else "\r"
        }
    }
}

/** Splits the text into rows of fields; quotes may hold the separator and the line breaks; `""` is a quote. */
private fun parse(text: String, delimiter: Char, newline: String, maxRows: Int = Int.MAX_VALUE): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    var field = StringBuilder()
    var index = 0
    var inQuotes = false
    var fieldStart = true
    while (index < text.length && rows.size < maxRows) {
        val char = text[index]
        when {
            inQuotes && char == '"' && text.getOrNull(index + 1) == '"' -> {
                field.append('"')
                index += 2
            }

            inQuotes && char == '"' -> {
                inQuotes = false
                index += 1
            }

            inQuotes -> {
                field.append(char)
                index += 1
            }

            char == '"' && fieldStart -> {
                inQuotes = true
                fieldStart = false
                index += 1
            }

            char == delimiter -> {
                row.add(field.toString())
                field = StringBuilder()
                fieldStart = true
                index += 1
            }

            text.startsWith(newline, index) -> {
                row.add(field.toString())
                rows.add(row)
                row = mutableListOf()
                field = StringBuilder()
                fieldStart = true
                index += newline.length
            }

            else -> {
                field.append(char)
                fieldStart = false
                index += 1
            }
        }
    }
    if (rows.size < maxRows && (index >= text.length)) {
        row.add(field.toString())
        rows.add(row)
    }
    return rows
}

/** The separator that gives rows of the same width, as Papa Parse chooses it among `;`, `,` and tab; `,` by default. */
private fun guessDelimiter(text: String, newline: String): Char {
    var best: Char? = null
    var bestDelta = 0.0
    var maxFields = 0.0
    for (delimiter in DELIMITERS) {
        val preview = parse(text, delimiter, newline, PREVIEW_ROWS)
        val rows = preview
        var delta = 0.0
        var average = 0.0
        var previous: Int? = null
        for (row in rows) {
            average += row.size
            val before = previous
            if (before == null) {
                previous = row.size
            } else if (row.size > 0) {
                delta += kotlin.math.abs(row.size - before)
                previous = row.size
            }
        }
        if (rows.isNotEmpty()) average /= rows.size
        if ((best == null || delta <= bestDelta) && average > maxFields && average > MIN_AVERAGE_FIELDS) {
            best = delimiter
            bestDelta = delta
            maxFields = average
        }
    }
    return best ?: ','
}

/** The rows of a CSV text, the way the TypeScript core reads them (BOM dropped, separator guessed). */
internal fun readCsv(raw: String): List<List<String>> {
    val text = if (raw.startsWith(BOM)) raw.substring(1) else raw
    val newline = guessNewline(text)
    return parse(text, guessDelimiter(text, newline), newline)
}
