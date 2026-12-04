/*
 * Filename: GalleryTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GalleryTest {
    @Test
    fun theReferenceSetCoversTextCodeTablesAndMath() {
        assertEquals(9, REFERENCE_CARDS.size)
        assertEquals(REFERENCE_CARDS.size, REFERENCE_CARDS.map { it.title }.toSet().size)
        assertTrue(REFERENCE_CARDS.any { it.markdown.contains("\$\$") })
        assertTrue(REFERENCE_CARDS.any { it.markdown.contains("```") })
        assertTrue(REFERENCE_CARDS.any { it.markdown.contains("|---|") })
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theGalleryTabShowsTheTitleOfTheFirstCard() = runComposeUiTest {
        setContent { App(AppTab.CARDS) }
        onNodeWithText("Text styles").assertExists()
    }
}
