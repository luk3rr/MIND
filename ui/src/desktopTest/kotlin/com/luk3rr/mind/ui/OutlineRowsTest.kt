/*
 * Filename: OutlineRowsTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.ui.app.matchesOf
import com.luk3rr.mind.ui.app.outlineParents
import com.luk3rr.mind.ui.app.outlineRows
import com.luk3rr.mind.ui.app.shownEntry
import kotlin.test.Test
import kotlin.test.assertEquals

class OutlineRowsTest {
    private val entries = listOf(
        OutlineEntry("Célula", 1, 0),
        OutlineEntry("Membrana", 2, 1),
        OutlineEntry("Transporte pela membrana", 3, 2),
        OutlineEntry("Núcleo", 4, 1),
        OutlineEntry("Tecidos", 5, 0),
    )
    private val parents = outlineParents(entries)

    private fun shown(folded: Set<Int> = emptySet(), query: String = "") =
        outlineRows(entries, parents, folded, query).map { it.index }

    @Test
    fun theLevelsSayWhoIsInsideWhom() {
        assertEquals(listOf(-1, 0, 1, 0, -1), parents.toList())
        // A level that skips one still hangs under the entry before it.
        val skipping = listOf(OutlineEntry("a", 1, 0), OutlineEntry("b", 1, 2), OutlineEntry("c", 1, 1))
        assertEquals(listOf(-1, 0, 0), outlineParents(skipping).toList())
    }

    @Test
    fun whatIsInsideAFoldedEntryIsLeftOut() {
        assertEquals(listOf(0, 1, 2, 3, 4), shown())
        assertEquals(listOf(0, 4), shown(setOf(0)))
        // What was folded inside stays folded when the outer one opens.
        assertEquals(listOf(0, 1, 3, 4), shown(setOf(1)))
    }

    @Test
    fun aSearchShowsWhatItFindsAndTheWayToIt() {
        assertEquals(listOf(0, 1, 2), shown(setOf(0, 1), "MEMBRANA"))
        assertEquals(listOf(0, 3), shown(query = "nucleo"))
        assertEquals(emptyList(), shown(query = "enzima"))
        assertEquals(listOf(0, 1, 2, 3, 4), shown(query = "  "))
    }

    @Test
    fun theCurrentEntryHiddenByAFoldIsShownByTheOneAbove() {
        val folded = outlineRows(entries, parents, setOf(1), "")
        assertEquals(1, shownEntry(folded, parents, 2))
        assertEquals(3, shownEntry(folded, parents, 3))
        assertEquals(-1, shownEntry(folded, parents, -1))
    }

    @Test
    fun theStretchesFoundAreThoseOfTheTitleAsWritten() {
        assertEquals(listOf(0..3), matchesOf("Célula", "celu"))
        assertEquals(listOf(0..1, 3..4), matchesOf("ab ab", "ab"))
        // Accents written as marks after their letters stay with them.
        assertEquals(listOf(0..4), matchesOf("Ce\u0301lula", "celu"))
        assertEquals(listOf(0..2), matchesOf("Pe\u0301 de página", "pe"))
    }
}
