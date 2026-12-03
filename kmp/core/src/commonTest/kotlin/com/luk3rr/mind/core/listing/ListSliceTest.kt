/*
 * Filename: ListSliceTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.listing

import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.study.clozePlain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun item(status: String = "approved", topicId: Int? = 3) = ItemInfo(
    1, "card", "qa", "frente", "verso", status, topicId, topicId?.let { "Célula" }, 7, "Biologia", false,
    "2026-03-10T15:00:00.000Z", "manual", "", null, false,
)

class ListSliceTest {
    private val words = listOf("Mitocôndria produz energia", "Ribossomo faz proteínas", "Energia nuclear")

    private fun found(query: String) = sliceOf(words, query, 1, 10) { it }.items

    @Test
    fun everyWordIsFoundIgnoringCaseAndAccents() {
        assertEquals(listOf(words[0]), found("  ENERGIA  mitocondria "))
        assertEquals(listOf(words[1]), found("proteinas"))
        assertEquals(listOf(words[0]), found("mitoco\u0302ndria"))
        assertEquals(words, found("   "))
        assertEquals(emptyList(), found("lisossomo"))
    }

    @Test
    fun aPageShowsItsPartAndAGonePageBecomesTheLastOne() {
        val all = (1..45).toList()
        val second = sliceOf(all, "", 2, 20) { "$it" }
        assertEquals((21..40).toList(), second.items)
        assertEquals(listOf(21, 40, 2, 3), listOf(second.from, second.to, second.page, second.pageCount))
        val beyond = sliceOf(all, "", 9, 20) { "$it" }
        assertEquals(listOf(41, 45, 3), listOf(beyond.from, beyond.to, beyond.page))
        assertEquals(45, beyond.matched.size)
    }

    @Test
    fun anEmptyListHasOneEmptyPage() {
        val slice = sliceOf(emptyList<Int>(), "x", 0, 20) { "$it" }
        assertEquals(listOf(0, 0, 1, 1), listOf(slice.from, slice.to, slice.page, slice.pageCount))
    }

    @Test
    fun theStatusInUseLeavesTheDiscardedOut() {
        assertTrue(ItemFilter().accepts(item("draft")))
        assertFalse(ItemFilter().accepts(item("discarded")))
        assertTrue(ItemFilter(StatusChoice.ALL).accepts(item("discarded")))
        assertTrue(ItemFilter(StatusChoice.DISCARDED).accepts(item("discarded")))
        assertTrue(ItemFilter(StatusChoice.APPROVED).accepts(item("approved")))
        assertFalse(ItemFilter(StatusChoice.DRAFT).accepts(item("approved")))
    }

    @Test
    fun eachFieldOfTheFilterNarrowsTheList() {
        assertTrue(ItemFilter(kind = "card", origin = "manual", materialId = 7, topicId = 3).accepts(item()))
        assertFalse(ItemFilter(kind = "question").accepts(item()))
        assertFalse(ItemFilter(origin = "import").accepts(item()))
        assertFalse(ItemFilter(materialId = 8).accepts(item()))
        assertFalse(ItemFilter(topicId = WITHOUT_TOPIC).accepts(item()))
        assertTrue(ItemFilter(topicId = WITHOUT_TOPIC).accepts(item(topicId = null)))
    }

    @Test
    fun aClozeIsReadableInOneLine() {
        assertEquals("A [célula] tem [DNA].", clozePlain("A {{c1::célula}} tem {{c2::DNA}}."))
    }
}
