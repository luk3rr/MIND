/*
 * Filename: WordDiffTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

class WordDiffTest {
    private fun List<DiffSegment>.without(kind: DiffKind) = filter { it.kind != kind }.joinToString("") { it.text }

    private fun List<DiffSegment>.only(kind: DiffKind) = filter { it.kind == kind }.map { it.text }

    @Test
    fun theWordsThatChangeAreMarkedAndTheOthersKept() {
        val before = "Qual a funcao da mitocondria?"
        val after = "Qual a função da mitocôndria?"
        val diff = wordDiff(before, after)
        assertEquals(before, diff.without(DiffKind.ADDED))
        assertEquals(after, diff.without(DiffKind.REMOVED))
        assertEquals(listOf("funcao", "mitocondria?"), diff.only(DiffKind.REMOVED))
        assertEquals(listOf("função", "mitocôndria?"), diff.only(DiffKind.ADDED))
    }

    @Test
    fun equalEmptyAndWhollyDifferentTexts() {
        assertEquals(listOf(DiffSegment("igual", DiffKind.SAME)), wordDiff("igual", "igual"))
        assertEquals(listOf(DiffSegment("novo texto", DiffKind.ADDED)), wordDiff("", "novo texto"))
        assertEquals(listOf(DiffSegment("antigo texto", DiffKind.REMOVED)), wordDiff("antigo texto", ""))
        val diff = wordDiff("a b", "c d")
        assertEquals("a b", diff.without(DiffKind.ADDED))
        assertEquals("c d", diff.without(DiffKind.REMOVED))
        assertEquals(emptyList(), wordDiff("", ""))
    }

    @Test
    fun bothTextsAreRebuiltAfterInsertedWords() {
        val before = "A célula produz energia na mitocôndria."
        val after = "A célula eucarionte produz bastante  energia na mitocôndria."
        val diff = wordDiff(before, after)
        assertEquals(before, diff.without(DiffKind.ADDED))
        assertEquals(after, diff.without(DiffKind.REMOVED))
    }
}
