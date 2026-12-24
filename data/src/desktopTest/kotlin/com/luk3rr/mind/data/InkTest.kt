/*
 * Filename: InkTest.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.ink.InkDocument
import com.luk3rr.mind.core.ink.InkKind
import com.luk3rr.mind.core.ink.InkMark
import com.luk3rr.mind.core.ink.InkShape
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NOW = 1_773_154_800_000L

private fun <T> Result<T>.data(): T {
    if (this is Result.Fail) throw AssertionError(error.toString())
    return (this as Result.Ok<T>).data
}

private fun mark(uid: String, createdAt: String, kind: InkKind = InkKind.PEN) =
    InkMark(uid, 1, InkShape(kind, 0x1E63D6, 2f, points = listOf(1f, 2f, 3f, 4f)), createdAt)

/** The drawings over a real `acervo.db`, in a folder that is removed after each test. */
class InkTest {
    private val data = scratchFolder("mind-ink-data")
    private val library = scratchFolder("mind-ink-library")

    @AfterTest
    fun remove() {
        data.deleteRecursively()
        library.deleteRecursively()
    }

    private fun core(): CoreApi = MindCore.open(data.absolutePath, { NOW }, { 0 })

    private fun CoreApi.close() = (this as AutoCloseable).close()

    @Test
    fun marksOfABookComeBackInOrderAndErasedOnesDoNot() = runBlocking {
        writeSyntheticPdf(library.resolve("a.pdf"), 1)
        val first = core()
        first.dataFolder.start().data()
        first.acervo.scan(library.absolutePath).data()
        val book = InkDocument.Book(first.acervo.load(library.absolutePath).data().books.single().uid)
        assertEquals(emptyList(), first.ink.load(book).data())
        val older = mark("a", "2026-12-24T10:00:00.000Z")
        val newer = mark("b", "2026-12-24T11:00:00.000Z", InkKind.ELLIPSE)
        first.ink.save(book, listOf(newer, older)).data()
        assertEquals(listOf(older, newer), first.ink.load(book).data())
        first.ink.save(book, listOf(older.copy(deleted = true))).data()
        first.close()

        val again = core()
        assertEquals(listOf(newer), again.ink.load(book).data())
        // Undoing the erasing writes the mark again.
        again.ink.save(book, listOf(older)).data()
        assertEquals(listOf(older, newer), again.ink.load(book).data())
        again.close()
    }
}
