/*
 * Filename: mentions/MentionSyntaxTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mentions

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val CARD = MentionRef(MentionKind.CARD, "c1")
private val MATERIAL = MentionRef(MentionKind.MATERIAL, "l12:2026-12-01T10:00:00.000Z", "ws-uuid")

class MentionSyntaxTest {
    @Test
    fun whatIsWrittenIsReadBack() {
        listOf(
            Mention(CARD, "PORT-7 Exercícios de crase"),
            Mention(MATERIAL, "Guia [v2] *final* a_b\\c.pdf"),
            Mention(MentionRef(MentionKind.BOOK, "um livro (novo)/1%"), "Livro"),
            Mention(MentionRef(MentionKind.SUBJECT, "s1"), "Álgebra"),
        ).forEach { mention ->
            val text = "antes ${MentionSyntax.markdown(mention)} depois"
            val found = MentionSyntax.find(text).single()
            assertEquals(mention, found.mention)
            assertEquals(MentionSyntax.markdown(mention), text.substring(found.start, found.end))
        }
    }

    @Test
    fun otherLinksAndCodeAreNotMentions() {
        val link = MentionSyntax.markdown(Mention(CARD, "x"))
        assertEquals(0, MentionSyntax.find("[site](https://example.com) [a](mind://lane/1)").size)
        assertEquals(0, MentionSyntax.find("`$link` e\n```\n$link\n```").size)
        assertEquals(1, MentionSyntax.find("`code` $link").size)
        assertNull(MentionSyntax.parseUri("mind://material/only-one"))
        assertNull(MentionSyntax.parseUri("mind://card/%Z"))
    }

    @Test
    fun aMentionWrittenWithoutTheAtStillCounts() {
        assertEquals("Guia", MentionSyntax.find("[Guia](mind://card/c1)").single().mention.label)
    }

    @Test
    fun namesAreBroughtUpToDateAndTheUnknownStay() {
        val text = "${MentionSyntax.markdown(Mention(CARD, "velho"))} e " +
            MentionSyntax.markdown(Mention(MATERIAL, "apagado"))
        val updated = MentionSyntax.relabel(text) { if (it == CARD) "novo" else null }
        assertEquals(listOf("novo", "apagado"), MentionSyntax.find(updated).map { it.mention.label })
    }

    @Test
    fun removingAMentionLeavesNoDoubleSpace() {
        val link = MentionSyntax.markdown(Mention(CARD, "x"))
        fun removed(text: String) = MentionSyntax.remove(text, MentionSyntax.find(text).single())
        assertEquals("ler hoje", removed("ler $link hoje"))
        assertEquals("hoje", removed("$link hoje"))
        assertEquals("ler ", removed("ler $link"))
    }
}
