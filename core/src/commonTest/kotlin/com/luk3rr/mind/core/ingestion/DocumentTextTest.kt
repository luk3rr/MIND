/*
 * Filename: DocumentTextTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DocumentTextTest {
    @Test
    fun linesAreJoinedIntoParagraphsAndHyphensAreRemoved() {
        assertEquals("", reflowParagraphs(" \n\n "))
        assertEquals("um\n\ndois", reflowParagraphs("um\r\n \r\ndois\n"))
        assertEquals("independente", reflowParagraphs("inde-\npendente"))
        val text = "uma linha bem comprida que continua\nfim.\noutra linha bem comprida até o final"
        assertEquals(
            "uma linha bem comprida que continua fim.\n\noutra linha bem comprida até o final",
            reflowParagraphs(text),
        )
        assertEquals("a. b c", reflowParagraphs("a.\nb\nc"))
    }

    @Test
    fun headingsOpenSectionsAndTextGathersUnderThem() {
        val segments = blocksToSegments(
            listOf(
                Block.Text("solto"),
                Block.Heading(1, "A"),
                Block.Heading(2, "B"),
                Block.Text("um"),
                Block.Text("dois"),
                Block.Heading(2, "C"),
                Block.Text(" "),
                Block.Heading(1, "D"),
                Block.Text("três"),
            ),
        )
        assertEquals(listOf("solto", "um\n\ndois", "três"), segments.map { it.text })
        assertEquals(listOf(null, "A > B", "D"), segments.map { it.section })
    }

    @Test
    fun aRowKeepsItsDifferentCellsAndTextIsSqueezed() {
        assertEquals("A | B", rowText(listOf("A", "", "B", "A")))
        assertNull(rowText(listOf("", "")))
        assertEquals("a b", squeeze("  a \n\t b "))
    }
}
