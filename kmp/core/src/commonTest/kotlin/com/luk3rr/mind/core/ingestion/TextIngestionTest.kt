/*
 * Filename: TextIngestionTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextIngestionTest {
    @Test
    fun linesBreakAtEveryKindOfLineEnding() {
        assertEquals(listOf("a", "b", "c", "d", "e", ""), jsLines("a\r\nb\rc\nd\u2028e\u2029"))
        assertEquals(listOf(""), jsLines(""))
    }

    @Test
    fun blankLinesSplitOnlyWhereAWhitespaceRunHasTwoLineBreaks() {
        assertEquals(listOf("a", "b"), splitBlankLines("a\n\nb"))
        assertEquals(listOf("a", "  b"), splitBlankLines("a\n \t\n  b"))
        assertEquals(listOf("a", "b"), splitBlankLines("a\n\n\n\nb"))
        assertEquals(listOf("a\n b"), splitBlankLines("a\n b"))
        assertEquals(listOf("", "x"), splitBlankLines("\n\nx"))
    }

    @Test
    fun aHeadingNeedsOneToSixHashesAndASpace() {
        assertEquals(1 to "Título", headingOf("# Título"))
        assertEquals(3 to "Título", headingOf("###   Título   ##  "))
        assertEquals(2 to "", headingOf("## #"))
        assertEquals(6 to "x", headingOf("###### x"))
        assertNull(headingOf("####### x"))
        assertNull(headingOf("#Sem espaço"))
        assertNull(headingOf("#"))
        assertNull(headingOf("texto"))
    }

    @Test
    fun markdownOpensSectionsKeepsTheirPathAndIgnoresHeadingsInFences() {
        val text = "# A\nsolto\n\n## B\num\ndois\n\n```\n# não\n```\n\n# C\nfim\n"
        val segments = markdownSegments(text)
        assertEquals(listOf("A", "A > B", "C"), segments.map { it.section })
        assertEquals("um dois\n\n``` # não ```", segments[1].text)
        val plain = markdownSegments("# A\ntexto\n\noutro", isMarkdown = false)
        assertEquals(listOf(Segment("# A texto\n\noutro")), plain)
        assertTrue(markdownSegments("  \n\n").isEmpty())
    }

    @Test
    fun aTextIsReadFromUtf8WithOrWithoutAByteOrderMark() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "## T\nok".encodeToByteArray()
        val done = mutableListOf<Pair<Double, String>>()
        val result = extractText(bom, true) { value, note -> done += value to note }
        assertEquals("T", result.segments.single().section)
        assertEquals(listOf(1.0 to "texto lido"), done)
        val notUtf8 = assertFailsWith<ExtractionException> { extractText(byteArrayOf(0x63, 0xE9.toByte()), false) }
        assertEquals("O arquivo não está em UTF-8.", notUtf8.message)
        val empty = assertFailsWith<ExtractionException> { extractText(" \n".encodeToByteArray(), false) }
        assertEquals("O arquivo não tem texto.", empty.message)
    }

    @Test
    fun chunksNeverCrossASectionAndLongTextIsSplitAtSentences() {
        val paragraph = "Uma frase com palavras. ".repeat(100).trim()
        val chunks = chunkSegments(listOf(Segment(paragraph, section = "S"), Segment("curto", page = 2)))
        assertTrue(chunks.size > 2)
        assertTrue(chunks.dropLast(1).all { it.section == "S" && it.text.length <= HARD_MAX_CHARS })
        assertEquals(ChunkDraft(2, null, "curto"), chunks.last())
        val glued = "x".repeat(HARD_MAX_CHARS * 2 + 10)
        val pieces = chunkSegments(listOf(Segment(glued))).map { it.text }
        assertEquals(glued, pieces.joinToString(""))
        assertTrue(pieces.all { it.length <= HARD_MAX_CHARS })
        val words = "palavra ".repeat(400).trim()
        assertTrue(chunkSegments(listOf(Segment(words))).all { it.text.length <= HARD_MAX_CHARS })
        val many = (0 until 6).joinToString("\n\n") { "p".repeat(500) }
        assertEquals(listOf(2, 2, 2), chunkSegments(listOf(Segment(many))).map { it.text.split("\n\n").size })
    }

    @Test
    fun aFileNameKeepsOnlySafeCharactersAndALowercaseExtension() {
        assertEquals("Resumo_ célula_.md", sanitizeFilename("Resumo: célula?.MD"))
        assertEquals("aula.pdf", sanitizeFilename("C:\\pasta\\aula.PDF"))
        assertEquals("material.txt", sanitizeFilename("/tmp/..txt"))
        assertEquals("material", sanitizeFilename("..."))
        assertEquals("sem", sanitizeFilename("dir/sem/"))
        assertEquals("a".repeat(120) + ".md", sanitizeFilename("a".repeat(300) + ".md"))
    }
}
