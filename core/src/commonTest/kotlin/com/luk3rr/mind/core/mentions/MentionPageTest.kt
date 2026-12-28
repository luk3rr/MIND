/*
 * Filename: mentions/MentionPageTest.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mentions

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val BOOK = MentionRef(MentionKind.BOOK, "b1")
private const val OLD_LINK = "[@Gramática](mind://book/b1)"

/** The page a mention of a book or of a material cites. */
class MentionPageTest {
    private fun one(text: String) = MentionSyntax.find(text).single()

    @Test
    fun aPageIsWrittenAfterTheLinkAndReadBack() {
        val mention = Mention(BOOK, "Gramática", 12)
        val text = MentionSyntax.markdown(mention)
        assertEquals("$OLD_LINK[](mind://page/12)", text)
        assertEquals(mention, one("ver $text hoje").mention)
    }

    @Test
    fun aLinkWithoutAPageStaysAsItWas() {
        assertNull(one(OLD_LINK).mention.page)
        assertEquals(OLD_LINK, MentionSyntax.markdown(Mention(BOOK, "Gramática")))
    }

    @Test
    fun aPageThatIsNotOneIsIgnoredAndKeptInsideTheMention() {
        listOf("0", "-3", "abc", "", "99999999999").forEach { bad ->
            val found = one("$OLD_LINK[](mind://page/$bad) fim")
            assertNull(found.mention.page, bad)
            assertEquals(" fim", "$OLD_LINK[](mind://page/$bad) fim".substring(found.end), bad)
        }
        assertEquals(OLD_LINK, MentionSyntax.markdown(Mention(BOOK, "Gramática", 0)))
    }

    @Test
    fun onlyBooksAndMaterialsHaveAPage() {
        val card = Mention(MentionRef(MentionKind.CARD, "c1"), "Card", 3)
        assertNull(one(MentionSyntax.markdown(card)).mention.page)
        assertNull(one("[@Card](mind://card/c1)[](mind://page/3)").mention.page)
    }

    /** The previous version knew only the link: it must still read the same target from a mention with a page. */
    @Test
    fun theVersionBeforePagesReadsTheSameMention() {
        val old = Regex("""\[@?((?:\\.|[^\\\[\]\n])*)]\(mind://([a-z]+)/([^()\s]+)\)""")
        val written = MentionSyntax.markdown(Mention(BOOK, "Gramática", 12))
        val read = old.findAll(written).mapNotNull { MentionSyntax.parseUri("mind://${it.groupValues[2]}/b1") }
        assertEquals(listOf(BOOK), read.toList())
        assertNull(MentionSyntax.parseUri("mind://page/12"))
    }

    @Test
    fun renamingKeepsThePageAndRemovingTakesIt() {
        val text = "ler ${MentionSyntax.markdown(Mention(BOOK, "velho", 7))} hoje"
        assertEquals(Mention(BOOK, "novo", 7), one(MentionSyntax.relabel(text) { "novo" }).mention)
        assertEquals("ler hoje", MentionSyntax.remove(text, one(text)))
        assertNull(one(MentionEditing.change(text, one(text), one(text).mention.copy(page = null))).mention.page)
    }

    @Test
    fun thePageTypedAtTheEndOfAQueryIsSplitFromTheName() {
        assertEquals(PagedQuery("gram", 12), MentionEditing.paged("gram:12"))
        assertEquals(PagedQuery("guia de crase", 3), MentionEditing.paged("guia de crase: 3"))
        assertEquals(PagedQuery("gram", null), MentionEditing.paged("gram:"))
        assertEquals(PagedQuery("gram", null), MentionEditing.paged("gram:0"))
        assertEquals(PagedQuery("gram:x", null), MentionEditing.paged("gram:x"))
        assertEquals(PagedQuery("parte 2", null), MentionEditing.paged("parte 2"))
    }

    @Test
    fun aPageBeyondTheEndIsTheLastOneAndWhatHasNoPagesHasNone() {
        val book = MentionTarget(MentionKind.BOOK, "b1", "Gramática", "Acervo", pages = 300)
        assertEquals(12, book.pageFor(12))
        assertEquals(300, book.pageFor(999))
        assertNull(book.pageFor(0))
        assertEquals(999, MentionTarget(MentionKind.BOOK, "b2", "x", "Acervo").pageFor(999))
        val notes = MentionTarget(MentionKind.MATERIAL, "m", "Notas", "W", materialKind = "md", pages = 3)
        assertNull(notes.pageFor(1))
    }
}
