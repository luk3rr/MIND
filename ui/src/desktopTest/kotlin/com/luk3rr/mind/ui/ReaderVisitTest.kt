/*
 * Filename: ReaderVisitTest.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.ui.app.ReaderModel
import com.luk3rr.mind.ui.app.ReaderTarget
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A page opened from a mention is only a look: where the person stopped stays until they move on. */
class ReaderVisitTest {
    private val reader = ScriptedReader(pages = 20).apply { lastPage = 5 }
    private val core = ScriptedCore(ScriptedStudy(cards(1)), library = library(), reader = reader)

    private fun model() = ReaderModel(core, 1, ReaderTarget(1))

    @Test
    fun aVisitAskedBeforeThePdfIsOpenStartsThereAndSavesNothing() = runBlocking {
        val model = model()
        model.visit(12)
        model.load()
        model.savePosition()
        assertEquals(12, model.page)
        assertEquals(emptyList(), reader.saved.toList())
        assertNull(model.notice)
    }

    @Test
    fun goingToAnotherPageMakesItReadingAgain() = runBlocking {
        val model = model()
        model.load()
        model.visit(12)
        // The list reports the page it landed on; that is not moving.
        model.seen(12)
        model.savePosition()
        assertEquals(emptyList(), reader.saved.toList())
        assertEquals(12, model.jump?.page)

        model.goTo(13)
        model.goTo(12)
        model.savePosition()
        assertEquals(listOf(12), reader.saved.toList())
    }

    @Test
    fun aPageBeyondTheEndOpensTheLastOneAndSaysSo() = runBlocking {
        val model = model()
        model.visit(99)
        model.load()
        assertEquals(20, model.page)
        assertTrue("20 páginas" in checkNotNull(model.notice))
        model.seen(19)
        assertNull(model.notice)
    }
}
