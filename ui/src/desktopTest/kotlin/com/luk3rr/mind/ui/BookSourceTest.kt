/*
 * Filename: BookSourceTest.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.AcervoApi
import com.luk3rr.mind.core.BookReaderApi
import com.luk3rr.mind.core.acervo.BookReaderInfo
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.contract.ReaderInfo
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.ui.app.BookSource
import com.luk3rr.mind.ui.app.ReaderModel
import com.luk3rr.mind.ui.app.ReaderTarget
import com.luk3rr.mind.ui.app.ReadingMode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class FakeBooks(var zoom: Double? = 1.5, var continuous: Boolean? = true) : AcervoApi {
    val saved = mutableListOf<List<Any?>>()
    val released = mutableListOf<String>()
    var opened = 0

    override val reader = object : BookReaderApi {
        override suspend fun info(root: String, uid: String): Result<BookReaderInfo> {
            opened += 1
            val pages = List(5) { PageSize(595.0, 842.0) }
            return Result.Ok(BookReaderInfo(ReaderInfo("Livro", 5, pages, 3), zoom, continuous))
        }

        override suspend fun release(root: String, uid: String): Result<EmptyOutput> {
            released += uid
            return Result.Ok(EmptyOutput())
        }
    }

    override suspend fun saveState(uid: String, page: Int, zoom: Double?, continuous: Boolean?): Result<EmptyOutput> {
        saved += listOf(uid, page, zoom, continuous)
        return Result.Ok(EmptyOutput())
    }
}

/** A book of the catalog in the reader: its own page, zoom and mode, no generation and no touching the global mode. */
class BookSourceTest {
    private val books = FakeBooks()
    private val core = ScriptedCore(ScriptedStudy(emptyList()), acervo = books)
    private val global = ReadingMode()
    private val own = ReadingMode()
    private val model = ReaderModel(core, 0, ReaderTarget(0), own, BookSource(core, "/livros", "b1"))

    @Test
    fun aBookResumesWhereItWasLeftWithItsOwnZoomAndModeAndTheGlobalModeStays() = runTest {
        assertFalse(global.continuous)
        model.load()

        assertEquals(3, model.page)
        assertEquals(1.5f, model.zoom)
        assertTrue(own.continuous)
        assertFalse(global.continuous)
        assertFalse(model.canGenerate)
        assertFalse(model.opensOriginals)
    }

    @Test
    fun theStateIsKeptForTheBookAndTheFileIsLetGoWhenTheReaderCloses() = runTest {
        model.load()
        model.savePosition()
        model.close()

        assertEquals(listOf(listOf<Any?>("b1", 3, 1.5, true)), books.saved)
        assertEquals(listOf("b1"), books.released)
    }
}
