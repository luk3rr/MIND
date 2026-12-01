/*
 * Filename: ImportReadingTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.importing

import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun same(text: String) = text.trim().lowercase()

private fun card(vararg cells: String) = parseRow(
    ImportKind.CARD,
    mapOf("subtipo" to 0, "frente" to 1, "verso" to 2, "topico" to 3),
    cells.toList(),
    emptyMap(),
    ::same,
)

class ImportReadingTest {
    @Test
    fun theSeparatorIsGuessedAmongSemicolonCommaAndTab() {
        assertEquals(listOf(listOf("a", "b", "c"), listOf("1", "2", "3"), listOf("")), readCsv("a;b;c\n1;2;3\n"))
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), readCsv("a,b\n1,2"))
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), readCsv("a\tb\n1\t2"))
        assertEquals(listOf(listOf("only")), readCsv("only"))
    }

    @Test
    fun quotesHoldTheSeparatorTheLineBreakAndAQuote() {
        val rows = readCsv("a;b;c\r\n\"x;y\";\"he said \"\"hi\"\"\nsoon\";z\r\n")
        assertEquals(listOf("a", "b", "c"), rows[0])
        assertEquals(listOf("x;y", "he said \"hi\"\nsoon", "z"), rows[1])
    }

    @Test
    fun columnNamesLoseAccentsCapitalsAndSpaces() {
        assertEquals("explicacao", columnName(" Explicação "))
        assertEquals("alternativa_a", columnName("Alternativa A"))
        assertEquals("multipla_escolha", columnName("múltipla-escolha"))
        val mapped = mapColumns(ImportKind.CARD, listOf("Frente", "Tópico"))
        assertEquals(listOf("verso"), mapped.missing)
        assertEquals(1, mapped.columns["topico"])
    }

    @Test
    fun aCardRowIsReadOrRefusedInPortuguese() {
        val ok = assertNotNull(card("", "Frente", "Verso", "  Um   tópico ").row)
        assertTrue(ok.draft is CardDraft)
        assertEquals("Um tópico", ok.topic)
        assertEquals(
            "Subtipo desconhecido: xis. Use pergunta_resposta, lacuna, comparar ou verdadeiro_falso.",
            card("xis", "a", "b", "").problem,
        )
        assertEquals("A frente do card não pode ficar vazia.", card("", "", "b", "").problem)
        assertEquals("O tópico tem mais de 80 caracteres.", card("", "a", "b", "t".repeat(81)).problem)
        assertEquals("Um card de lacuna precisa de {{c1::termo}} na frente.", card("lacuna", "sem", "", "").problem)
        assertNull(card("lacuna", "A {{c1::água}} ferve", "", "").problem)
    }

    @Test
    fun aQuestionRowGetsItsSubtypeFromTheOptions() {
        val columns = mapOf(
            "subtipo" to 0,
            "enunciado" to 1,
            "alternativa_a" to 2,
            "alternativa_b" to 3,
            "motivo_a" to 4,
            "motivo_b" to 5,
            "gabarito" to 6,
            "explicacao" to 7,
        )
        fun read(vararg cells: String) = parseRow(ImportKind.QUESTION, columns, cells.toList(), emptyMap(), ::same)
        val mc = assertNotNull(read("", "Q?", "Um", "Dois", "a", "b", "a", "Porque").row).draft as QuestionDraft
        assertEquals("A", mc.answer)
        assertEquals(2, mc.options.size)
        val ce = assertNotNull(read("", "Q?", "", "", "", "", "errado", "Porque").row).draft as QuestionDraft
        assertEquals("E", ce.answer)
        assertEquals(
            "Preencha as alternativas em ordem (A, B, C...), sem pular letras.",
            read("", "Q?", "", "Dois", "", "b", "A", "x").problem,
        )
        assertEquals(
            "Escolha uma das alternativas como correta.",
            read("", "Q?", "Um", "Dois", "a", "b", "ABC", "x").problem,
        )
        assertEquals(
            "Alternativa B: Duas alternativas não podem ser iguais.",
            read("", "Q?", "Igual", "igual", "a", "b", "A", "x").problem,
        )
    }

    @Test
    fun theTemplateIsWrittenLikeTheOneThatExcelOpensInPortuguese() {
        val text = templateCsv(ImportKind.CARD)
        assertTrue(text.startsWith("﻿subtipo;frente;verso;topico\r\n"))
        assertTrue(text.endsWith("\r\n"))
        assertEquals(3, text.trimEnd().split("\r\n").size)
        assertTrue(instructionsOf(ImportKind.QUESTION).first().startsWith("Template de questões"))
    }

    @Test
    fun aTableKeepsTheLineNumbersAndRefusesAFileWithNothing() {
        val (table, format) = tableFromBytes("a;b\n\n1;2\n".encodeToByteArray(), ".csv", ImportFormats.None)
        assertEquals("csv", format)
        assertEquals(listOf(3), table.rows.map { it.line })
        assertFailsWith<ImportFailure> { tableFromBytes(ByteArray(0), ".csv", ImportFormats.None) }
        assertFailsWith<ImportFailure> { readTable("notes.txt", ByteArray(0), ImportFormats.None) }
        assertFailsWith<ImportFailure> { readTable("book.xlsx", "texto".encodeToByteArray(), ImportFormats.None) }
    }
}
