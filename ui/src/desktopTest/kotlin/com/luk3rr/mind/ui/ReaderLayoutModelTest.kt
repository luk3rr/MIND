/*
 * Filename: ReaderLayoutModelTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.contract.LayoutLine
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.ui.app.ReaderModel
import com.luk3rr.mind.ui.app.ReaderTarget
import com.luk3rr.mind.ui.app.TextPos
import com.luk3rr.mind.ui.app.TextSelection
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun line(text: String, y: Double) = LayoutLine(text, List(text.length + 1) { 50.0 + it * 10.0 }, y, 12.0)

private fun layout(vararg texts: String) =
    PageLayout(595.0, 842.0, texts.mapIndexed { index, text -> line(text, 50.0 + index * 20.0) }, false)

/** The lines of the pages in the model of the reader and the passage a selection makes of them. */
class ReaderLayoutModelTest {
    private val reader = ScriptedReader(pages = 3).apply {
        layouts = mapOf(
            1 to layout("fim da primeira", "última linha"),
            2 to layout("começo da segunda", "meio"),
            3 to layout("terceira página"),
        )
    }
    private val model = ReaderModel(ScriptedCore(ScriptedStudy(emptyList()), reader = reader), 1, ReaderTarget(1))

    @Test
    fun aPageIsReadOnceAndThenKept() = runTest {
        assertEquals("fim da primeira", model.layoutOf(1)?.lines?.first()?.text)
        model.layoutOf(1)
        assertEquals(listOf(1), reader.laidOut)
        assertNull(model.waitingFor)
    }

    @Test
    fun aSelectionAcrossPagesBecomesOnePassageWithItsPagesAndText() = runTest {
        model.selection.select(TextSelection(TextPos(1, 1, 0), TextPos(2, 0, 8)))
        model.selection.settle(model::layoutOf)
        val passage = assertNotNull(model.selection.passage)
        assertEquals(1, passage.firstPage)
        assertEquals(2, passage.lastPage)
        assertEquals("última linha começo d", passage.text)
        val box = assertNotNull(passage.firstBox)
        assertTrue(box.width > 0 && box.height > 0 && box.x + box.width <= 1.0)
        assertEquals(listOf(1, 2), reader.laidOut.sorted(), "only the pages it touches are read")
    }

    @Test
    fun aSelectionOfNothingIsNoPassageAndClearingForgetsIt() = runTest {
        model.selection.select(TextSelection(TextPos(1, 0, 3), TextPos(1, 0, 3)))
        model.selection.settle(model::layoutOf)
        assertNull(model.selection.passage)
        model.selection.select(TextSelection(TextPos(1, 0, 0), TextPos(1, 0, 4)))
        model.selection.settle(model::layoutOf)
        assertEquals("fim ", model.selection.passage?.text?.let { "$it " }?.take(4))
        model.selection.clear()
        assertNull(model.selection.text)
        assertNull(model.selection.passage)
    }
}
