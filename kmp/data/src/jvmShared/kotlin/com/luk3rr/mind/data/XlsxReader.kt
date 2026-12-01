/*
 * Filename: XlsxReader.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("CyclomaticComplexMethod", "ComplexCondition", "MagicNumber", "LongMethod", "NestedBlockDepth")

package com.luk3rr.mind.data

import com.luk3rr.mind.core.importing.ZipArchive
import java.math.BigDecimal

private const val MAX_PART = 64L * 1024 * 1024

private val TAG = Regex("<(/?)([A-Za-z0-9_:]+)((?:\"[^\"]*\"|'[^']*'|[^>\"'])*?)(/?)>")
private val ATTRIBUTE = Regex("([A-Za-z0-9_:]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')")

private fun unescape(text: String): String = Regex("&(#x?[0-9A-Fa-f]+|amp|lt|gt|quot|apos);").replace(text) {
    when (val name = it.groupValues[1]) {
        "amp" -> "&"

        "lt" -> "<"

        "gt" -> ">"

        "quot" -> "\""

        "apos" -> "'"

        else -> {
            val code = if (name[1] == 'x' || name[1] == 'X') name.substring(2).toInt(HEX) else name.substring(1).toInt()
            String(Character.toChars(code))
        }
    }
}

private const val HEX = 16

private fun attributes(raw: String): Map<String, String> =
    ATTRIBUTE.findAll(raw).associate { it.groupValues[1] to unescape(it.groupValues[2].ifEmpty { it.groupValues[3] }) }

/** A tag of the XML text and the text that follows it up to the next tag. */
private class Token(
    val closing: Boolean,
    val name: String,
    val attributes: Map<String, String>,
    val selfClosing: Boolean,
    val text: String,
)

private fun tokens(xml: String): List<Token> {
    val found = TAG.findAll(xml).toList()
    return found.mapIndexed { index, match ->
        val end = match.range.last + 1
        val next = if (index + 1 < found.size) found[index + 1].range.first else xml.length
        Token(
            match.groupValues[1] == "/",
            match.groupValues[2].substringAfter(':'),
            attributes(match.groupValues[3]),
            match.groupValues[4] == "/",
            xml.substring(end, next),
        )
    }
}

/** Column letters to a zero-based index: A is 0, AA is 26. */
private fun columnIndex(reference: String): Int {
    var index = 0
    for (char in reference) {
        if (char !in 'A'..'Z') break
        index = index * LETTERS + (char - 'A' + 1)
    }
    return index - 1
}

private const val LETTERS = 26

private val BUILTIN_DATE_FORMATS = (14..22).toSet() + (27..36) + (45..47) + (50..58)

/** Whether a custom number format shows a date or a time: it has a d, m, y, h or s outside quotes and brackets. */
private fun isDateFormat(format: String): Boolean {
    var quoted = false
    var bracket = false
    for (char in format.lowercase()) {
        when {
            char == '"' -> quoted = !quoted
            quoted -> Unit
            char == '[' -> bracket = true
            char == ']' -> bracket = false
            bracket -> Unit
            char in "dmyhs" -> return true
        }
    }
    return false
}

/** The number as JavaScript writes it: no `.0` for whole numbers, no exponent between 1e-7 and 1e21. */
internal fun jsNumber(value: Double): String {
    if (value.isNaN()) return "NaN"
    if (value.isInfinite()) return if (value > 0) "Infinity" else "-Infinity"
    val magnitude = kotlin.math.abs(value)
    if (magnitude == 0.0) return "0"
    if (magnitude >= 1e21 || magnitude < 1e-6) {
        val text = BigDecimal(value.toString()).round(java.math.MathContext(17)).stripTrailingZeros()
        val digits = text.unscaledValue().abs().toString()
        val exponent = digits.length - 1 - text.scale()
        val mantissa = if (digits.length == 1) digits else digits[0] + "." + digits.substring(1)
        return (if (value < 0) "-" else "") + mantissa + "e" + (if (exponent >= 0) "+" else "-") +
            kotlin.math.abs(exponent)
    }
    return BigDecimal(value.toString()).stripTrailingZeros().toPlainString()
}

/** The days since 1970 of a spreadsheet date serial, written `YYYY-MM-DD`. */
private fun dateText(serial: Double): String {
    val days = kotlin.math.floor(serial).toLong() - SERIAL_TO_EPOCH_DAYS
    val shifted = days + DAYS_FROM_0000_TO_1970
    val era = (if (shifted >= 0) shifted else shifted - (DAYS_PER_400_YEARS - 1)) / DAYS_PER_400_YEARS
    val dayOfEra = shifted - era * DAYS_PER_400_YEARS
    val yearOfEra =
        (dayOfEra - dayOfEra / DAYS_PER_4_YEARS + dayOfEra / DAYS_PER_100_YEARS - dayOfEra / (DAYS_PER_400_YEARS - 1)) /
            DAYS_PER_YEAR
    val dayOfYear = dayOfEra - (DAYS_PER_YEAR * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
    val month = (MONTH_STEP * dayOfYear + MONTH_BIAS) / MONTH_SPAN
    val day = dayOfYear - (MONTH_SPAN * month + MONTH_BIAS) / MONTH_STEP + 1
    val calendarMonth = if (month < MARCH_BASED_END) month + 3 else month - 9
    val year = yearOfEra + era * 400 + if (calendarMonth <= 2) 1 else 0
    return "%04d-%02d-%02d".format(year, calendarMonth, day)
}

private const val SERIAL_TO_EPOCH_DAYS = 25569L
private const val DAYS_FROM_0000_TO_1970 = 719_468L
private const val DAYS_PER_400_YEARS = 146_097L
private const val DAYS_PER_4_YEARS = 1460L
private const val DAYS_PER_100_YEARS = 36_524L
private const val DAYS_PER_YEAR = 365L
private const val MONTH_STEP = 5L
private const val MONTH_BIAS = 2L
private const val MONTH_SPAN = 153L
private const val MARCH_BASED_END = 10L

/** Reads the first sheet of an `.xlsx`: the values the program stored, never evaluating a formula. */
internal class XlsxReader(private val zip: ZipArchive) {
    private fun part(name: String): String? = zip.read(name, MAX_PART)?.decodeToString()

    private fun sharedStrings(): List<String> {
        val xml = part("xl/sharedStrings.xml") ?: return emptyList()
        val strings = mutableListOf<String>()
        var current: StringBuilder? = null
        var phonetic = 0
        var inText = false
        for (token in tokens(xml)) {
            when {
                token.name == "si" && !token.closing -> current = StringBuilder()

                token.name == "si" && token.closing -> {
                    strings += current.toString()
                    current = null
                }

                token.name == "rPh" -> phonetic += if (token.closing) -1 else 1

                token.name == "t" -> inText = !token.closing
            }
            if (inText && phonetic == 0 && !token.closing && token.name == "t") current?.append(unescape(token.text))
        }
        return strings
    }

    /** The number formats of the cell styles: `true` for the styles that show a date. */
    private fun dateStyles(): Set<Int> {
        val xml = part("xl/styles.xml") ?: return emptySet()
        val custom = mutableMapOf<Int, String>()
        val dates = mutableSetOf<Int>()
        var inXfs = false
        var index = 0
        for (token in tokens(xml)) {
            if (token.name == "numFmt" && !token.closing) {
                token.attributes["numFmtId"]?.toIntOrNull()?.let {
                    custom[it] = token.attributes["formatCode"].orEmpty()
                }
            }
            if (token.name == "cellXfs") inXfs = !token.closing
            if (inXfs && token.name == "xf" && !token.closing) {
                val id = token.attributes["numFmtId"]?.toIntOrNull() ?: 0
                if (id in BUILTIN_DATE_FORMATS || custom[id]?.let(::isDateFormat) == true) dates += index
                index += 1
            }
        }
        return dates
    }

    private fun firstSheetPath(): String {
        val workbook = part("xl/workbook.xml") ?: throw IllegalStateException("no workbook")
        val sheet = tokens(workbook).firstOrNull { it.name == "sheet" && !it.closing }
            ?: throw IllegalStateException("no sheet")
        val relation = sheet.attributes["id"] ?: sheet.attributes["r:id"]
        val rels = part("xl/_rels/workbook.xml.rels") ?: return "xl/worksheets/sheet1.xml"
        val target = tokens(rels).firstOrNull { it.name == "Relationship" && it.attributes["Id"] == relation }
            ?.attributes?.get("Target") ?: return "xl/worksheets/sheet1.xml"
        return if (target.startsWith("/")) target.substring(1) else "xl/$target"
    }

    fun rows(): List<List<String>> {
        val strings = sharedStrings()
        val dates = dateStyles()
        val xml = part(firstSheetPath()) ?: throw IllegalStateException("no sheet data")
        val grid = sortedMapOf<Int, MutableMap<Int, String>>()
        var row = -1
        var column = 0
        var type = ""
        var style = 0
        var value: String? = null
        var inline = StringBuilder()
        var inInline = false
        var inValue = false
        var cellOpen = false
        fun finish() {
            if (!cellOpen) return
            val text = when (type) {
                "s" -> value?.toIntOrNull()?.let { strings.getOrNull(it) }.orEmpty()
                "inlineStr" -> inline.toString()
                "str" -> value.orEmpty()
                "b" -> if (value == "1") "true" else "false"
                "e" -> ""
                else -> value?.toDoubleOrNull()?.let { if (style in dates) dateText(it) else jsNumber(it) }.orEmpty()
            }
            if (text.isNotEmpty() || row >= 0) grid.getOrPut(row) { mutableMapOf() }[column] = text
            cellOpen = false
        }
        for (token in tokens(xml)) {
            when {
                token.name == "row" && !token.closing -> row = (token.attributes["r"]?.toIntOrNull() ?: (row + 2)) - 1

                token.name == "c" && !token.closing -> {
                    finish()
                    column = token.attributes["r"]?.let(::columnIndex) ?: (column + 1)
                    type = token.attributes["t"].orEmpty()
                    style = token.attributes["s"]?.toIntOrNull() ?: 0
                    value = null
                    inline = StringBuilder()
                    cellOpen = !token.selfClosing
                    if (token.selfClosing) cellOpen = false
                }

                token.name == "c" && token.closing -> finish()

                token.name == "v" -> inValue = !token.closing

                token.name == "is" -> inInline = !token.closing
            }
            if (inValue && !token.closing && token.name == "v") value = unescape(token.text)
            if (inInline && !token.closing && token.name == "t") inline.append(unescape(token.text))
        }
        finish()
        if (grid.isEmpty()) return emptyList()
        val width = grid.values.maxOf { cells -> (cells.keys.maxOrNull() ?: -1) + 1 }
        return (0..grid.lastKey()).map { r ->
            val cells = grid[r].orEmpty()
            List(width) { cells[it].orEmpty() }
        }
    }
}
