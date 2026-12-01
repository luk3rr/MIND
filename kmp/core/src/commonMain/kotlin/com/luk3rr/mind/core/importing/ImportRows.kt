/*
 * Filename: importing/ImportRows.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("CyclomaticComplexMethod", "TooManyFunctions", "ReturnCount") // see the notes of each function

package com.luk3rr.mind.core.importing

import com.luk3rr.mind.core.authoring.draftProblem
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import com.luk3rr.mind.core.text.collapseSpaces
import com.luk3rr.mind.core.text.isJsSpace
import com.luk3rr.mind.core.text.trimJs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val LETTERS = listOf("a", "b", "c", "d", "e")
private const val MAX_TEXT = 5000
private const val MAX_OPTION_TEXT = 2000
private const val MAX_TOPIC_CHARS = 80
private const val MAX_KEY = 2
private val STAND_IN = JsonObject(mapOf("hash" to JsonPrimitive("0".repeat(64))))

private const val ACCENTED = "àáâãäåçèéêëìíîïñòóôõöùúûüýÿÀÁÂÃÄÅÇÈÉÊËÌÍÎÏÑÒÓÔÕÖÙÚÛÜÝ"
private const val PLAIN = "aaaaaaceeeeiiiinooooouuuuyyAAAAAACEEEEIIIINOOOOOUUUUY"

/** The text without the accents of the Latin letters, as NFD followed by the removal of the marks would leave it. */
private fun withoutMarks(text: String) = text.map { char ->
    val at = ACCENTED.indexOf(char)
    if (at >= 0) PLAIN[at] else char
}.joinToString("")

/** A column name as the template writes it: no accents, no capitals, `_` instead of spaces. */
internal fun columnName(raw: String): String {
    val folded = trimJs(withoutMarks(raw).lowercase())
    return buildString {
        var run = false
        for (char in folded) {
            if (isJsSpace(char) || char == '-') {
                run = true
            } else {
                if (run) append('_')
                run = false
                append(char)
            }
        }
        if (run) append('_')
    }
}

private val REQUIRED = mapOf(
    ImportKind.CARD to listOf("frente", "verso"),
    ImportKind.QUESTION to listOf("enunciado", "gabarito", "explicacao"),
)

/** Where each known column is in the header (the first one wins), or the required ones that are missing. */
internal class MappedColumns(val columns: Map<String, Int>, val missing: List<String>)

internal fun mapColumns(kind: ImportKind, header: List<String>): MappedColumns {
    val columns = LinkedHashMap<String, Int>()
    header.forEachIndexed { index, raw ->
        val name = columnName(raw)
        if (name in columnsOf(kind) && name !in columns) columns[name] = index
    }
    return MappedColumns(columns, REQUIRED.getValue(kind).filter { it !in columns })
}

/** The optional columns that name the picture files of a row, and the field each one fills. */
private val IMAGE_COLUMNS = mapOf(
    ImportKind.CARD to mapOf("imagem_frente" to "front", "imagem_verso" to "back"),
    ImportKind.QUESTION to mapOf(
        "imagem_enunciado" to "statement",
        "imagem_a" to "option.A",
        "imagem_b" to "option.B",
        "imagem_c" to "option.C",
        "imagem_d" to "option.D",
        "imagem_e" to "option.E",
        "imagem_explicacao" to "explanation",
    ),
)

/** Where the picture columns are in the header, field by field; empty for a file that has none. */
internal fun mapImageColumns(kind: ImportKind, header: List<String>): Map<String, Int> {
    val found = LinkedHashMap<String, Int>()
    header.forEachIndexed { index, raw ->
        val field = IMAGE_COLUMNS.getValue(kind)[columnName(raw)]
        if (field != null && field !in found) found[field] = index
    }
    return found
}

/** The file names of a cell: several are separated by `;`. */
internal fun fileNames(cell: String): List<String> = cell.split(";").map { trimJs(it) }.filter { it.isNotEmpty() }

/** A row turned into an item: the draft, the tidied topic and the picture files it names by field. */
internal class ParsedRow(val draft: ItemDraft, val topic: String?, val imageNames: Map<String, List<String>>)

/** A row that could be read, or what is wrong with it in Portuguese. */
internal class RowResult(val row: ParsedRow?, val problem: String?)

private fun bad(problem: String) = RowResult(null, problem)

private class DraftOrProblem(val draft: ItemDraft?, val problem: String?)

private fun describe(field: String, message: String): String {
    val option = Regex("^options\\.(\\d+)\\.").find(field)
    return if (option != null) {
        "Alternativa ${LETTERS.getOrElse(option.groupValues[1].toInt()) { "" }.uppercase()}: $message"
    } else {
        message
    }
}

/** The draft with these pictures standing in for the ones the files will give. */
internal fun withImages(draft: ItemDraft, images: JsonObject?): ItemDraft = when (draft) {
    is CardDraft -> draft.copy(images = images)
    is QuestionDraft -> draft.copy(images = images)
}

/** The first rule a draft breaks with these pictures standing in, as a message, or `null`. */
internal fun problemWith(draft: ItemDraft, fields: Collection<String>, normalize: (String) -> String): String? {
    val stood = if (fields.isEmpty()) null else JsonObject(fields.associateWith { JsonArray(listOf(STAND_IN)) })
    return draftProblem(withImages(draft, stood), normalize)?.let { describe(it.field, it.message) }
}

/** Turns the cells of one row into an item, or says in Portuguese what is wrong with it. */
internal fun parseRow(
    kind: ImportKind,
    columns: Map<String, Int>,
    cells: List<String>,
    imageColumns: Map<String, Int>,
    normalize: (String) -> String,
): RowResult {
    fun get(name: String): String = columns[name]?.let { trimJs(cells.getOrElse(it) { "" }) } ?: ""
    val tidy = collapseSpaces(get("topico"))
    if (tidy.length > MAX_TOPIC_CHARS) return bad("O tópico tem mais de $MAX_TOPIC_CHARS caracteres.")
    val topic = tidy.ifEmpty { null }
    val made = if (kind == ImportKind.CARD) cardDraft(::get) else questionDraft(::get)
    val draft = made.draft ?: return bad(checkNotNull(made.problem))
    val imageNames = LinkedHashMap<String, List<String>>()
    for ((field, index) in imageColumns) {
        val names = fileNames(cells.getOrElse(index) { "" })
        if (names.isNotEmpty()) imageNames[field] = names
    }
    // A field that names a picture may be only that picture: the names stand in for the pictures here.
    problemWith(draft, imageNames.keys, normalize)?.let { return bad(it) }
    return RowResult(ParsedRow(draft, topic, imageNames), null)
}

private fun cardDraft(get: (String) -> String): DraftOrProblem {
    val raw = columnName(get("subtipo"))
    val code = when {
        raw.isEmpty() -> "qa"
        else -> CARD_SUBTYPE_NAMES[raw] ?: raw.takeIf { it in setOf("qa", "cloze", "compare", "true_false") }
    }
    if (code == null) {
        return DraftOrProblem(
            null,
            "Subtipo desconhecido: ${get("subtipo")}. Use pergunta_resposta, lacuna, comparar ou verdadeiro_falso.",
        )
    }
    val front = get("frente")
    val back = get("verso")
    if (front.length > MAX_TEXT || back.length > MAX_TEXT) {
        return DraftOrProblem(null, "O texto tem mais de $MAX_TEXT caracteres.")
    }
    val subtype = CardSubtype.entries.first { it.name.lowercase() == code }
    return DraftOrProblem(CardDraft(subtype, front, back), null)
}

private class OptionCells(val text: String, val why: String)

private fun questionDraft(get: (String) -> String): DraftOrProblem {
    val options = LETTERS.map { OptionCells(get("alternativa_$it"), get("motivo_$it")) }
    val last = options.indexOfLast { it.text.isNotEmpty() || it.why.isNotEmpty() }
    val used = options.take(last + 1)
    if (used.any { it.text.isEmpty() && it.why.isEmpty() }) {
        return DraftOrProblem(null, "Preencha as alternativas em ordem (A, B, C...), sem pular letras.")
    }
    val raw = columnName(get("subtipo"))
    val code = when {
        raw.isEmpty() -> if (used.isNotEmpty()) "multiple_choice" else "certo_errado"
        else -> QUESTION_SUBTYPE_NAMES[raw] ?: raw.takeIf { it == "multiple_choice" }
    }
    if (code == null) {
        return DraftOrProblem(null, "Subtipo desconhecido: ${get("subtipo")}. Use multipla_escolha ou certo_errado.")
    }
    val statement = get("enunciado")
    val explanation = get("explicacao")
    if (statement.length > MAX_TEXT || explanation.length > MAX_OPTION_TEXT) {
        return DraftOrProblem(
            null,
            "O texto é longo demais (enunciado até $MAX_TEXT, explicação até $MAX_OPTION_TEXT caracteres).",
        )
    }
    if (used.any { it.text.length > MAX_OPTION_TEXT || it.why.length > MAX_OPTION_TEXT }) {
        return DraftOrProblem(null, "Uma alternativa tem mais de $MAX_OPTION_TEXT caracteres.")
    }
    var answer = get("gabarito").uppercase()
    if (code == "certo_errado") answer = mapOf("CERTO" to "C", "ERRADO" to "E")[answer] ?: answer
    // An answer longer than a letter is never one of the options; the sentinel gets the same refusal.
    if (answer.length > MAX_KEY) answer = "??"
    val subtype = QuestionSubtype.entries.first { it.name.lowercase() == code }
    val keyed = used.mapIndexed { index, cells ->
        FeedbackOption(LETTERS[index].uppercase(), cells.text, cells.why)
    }
    return DraftOrProblem(QuestionDraft(subtype, statement, keyed, answer, explanation), null)
}
