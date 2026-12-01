/*
 * Filename: importing/ImportTemplates.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.importing

/** What a spreadsheet of items holds: cards or questions. */
enum class ImportKind(val wire: String) { CARD("card"), QUESTION("question") }

/** The file formats of a template. */
enum class TemplateFormat(val wire: String) { CSV("csv"), XLSX("xlsx") }

/** The mark that tells Excel a CSV file is UTF-8. */
internal const val BOM = '﻿'

private val LETTERS = listOf("a", "b", "c", "d", "e")

internal val CARD_COLUMNS = listOf("subtipo", "frente", "verso", "topico")

internal val QUESTION_COLUMNS: List<String> =
    listOf("subtipo", "enunciado") + LETTERS.map { "alternativa_$it" } + LETTERS.map { "motivo_$it" } +
        listOf("gabarito", "explicacao", "topico")

internal fun columnsOf(kind: ImportKind): List<String> = if (kind == ImportKind.CARD) CARD_COLUMNS else QUESTION_COLUMNS

/** Values of the `subtipo` column as written in the spreadsheet, and as stored. */
internal val CARD_SUBTYPE_NAMES = mapOf(
    "pergunta_resposta" to "qa",
    "lacuna" to "cloze",
    "cloze" to "cloze",
    "comparar" to "compare",
    "verdadeiro_falso" to "true_false",
)

internal val QUESTION_SUBTYPE_NAMES = mapOf("multipla_escolha" to "multiple_choice", "certo_errado" to "certo_errado")

private val CARD_EXAMPLES = listOf(
    listOf("pergunta_resposta", "Qual é a capital da França?", "Paris.", "Geografia"),
    listOf("cloze", "A capital da França é {{c1::Paris}}.", "", "Geografia"),
)

private val QUESTION_EXAMPLES = listOf(
    listOf(
        "multipla_escolha",
        "Qual organela produz a maior parte do ATP da célula?",
        "Mitocôndria",
        "Ribossomo",
        "Lisossomo",
        "",
        "",
        "Realiza a respiração celular.",
        "Sintetiza proteínas.",
        "Digere material.",
        "",
        "",
        "A",
        "A mitocôndria concentra a cadeia respiratória.",
        "Biologia celular",
    ),
    listOf("certo_errado", "O núcleo da célula é onde ocorre a respiração celular.") + List(10) { "" } +
        listOf("E", "A respiração celular ocorre na mitocôndria.", "Biologia celular"),
)

internal fun examplesOf(kind: ImportKind): List<List<String>> =
    if (kind == ImportKind.CARD) CARD_EXAMPLES else QUESTION_EXAMPLES

/** The text of the instructions: one line each, written for the person filling the file. */
internal fun instructionsOf(kind: ImportKind): List<String> {
    val common = listOf(
        "Preencha uma linha por item, abaixo do cabeçalho. Apague as linhas de exemplo antes de importar.",
        "Não mude os nomes das colunas (maiúsculas e acentos não importam). Colunas extras são ignoradas.",
        "O arquivo pode ter até 5.000 linhas. Só os valores das células são lidos; fórmulas não são calculadas.",
        "topico (opcional): nome do tópico; se ainda não existir, ele é criado.",
    )
    return if (kind == ImportKind.CARD) {
        listOf("Template de cartões") + common + listOf(
            "subtipo (opcional): pergunta_resposta (padrão), lacuna, comparar ou verdadeiro_falso.",
            "frente e verso são obrigatórios, exceto o verso de uma lacuna.",
            "Lacuna: escreva a frente com {{c1::termo}} marcando o que fica escondido.",
            "Verdadeiro ou falso: o verso deve começar por Verdadeiro ou Falso.",
        )
    } else {
        listOf("Template de questões") + common + listOf(
            "subtipo (opcional): multipla_escolha (padrão quando há alternativas) ou certo_errado.",
            "enunciado, gabarito e explicacao são obrigatórios.",
            "Múltipla escolha: preencha de 2 a 5 alternativas em ordem (A, B, C...) e o motivo de cada uma; " +
                "gabarito é a letra da correta.",
            "Certo ou errado: deixe as alternativas em branco; gabarito é C (certo) ou E (errado).",
        )
    }
}

/** A field written like Papa Parse does: in quotes if it holds the separator, a quote, a line break or edge spaces. */
private fun quoted(field: String, delimiter: Char): String {
    val needs = field.any { it == delimiter || it == '"' || it == '\n' || it == '\r' } ||
        field.startsWith(' ') || field.endsWith(' ')
    return if (needs) "\"" + field.replace("\"", "\"\"") + "\"" else field
}

/** The template as a CSV file: UTF-8 with a BOM and `;` as the separator, which Excel opens in pt-BR. */
internal fun templateCsv(kind: ImportKind): String {
    val rows = listOf(columnsOf(kind)) + examplesOf(kind)
    return BOM + rows.joinToString("\r\n") { row -> row.joinToString(";") { quoted(it, ';') } } + "\r\n"
}
