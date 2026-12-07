/*
 * Filename: acervo/AcervoSessionTest.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.BookRow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val BOOK = BookRow("b1", "a/b.pdf", "pdf", "A book", null, "2026-12-07T00:00:00.000Z", deleted = false)

class AcervoSessionTest {
    private val memory = MemoryAcervo()
    private var writable = true
    private val database = AcervoDatabase(memory, "dir", listOf(ACERVO_MIGRATION)) { 1_000L }
    private val session = AcervoSession(database, { 1_000L }) { writable }

    @Test
    fun lookingAtAFolderWithoutACatalogDoesNotMakeOne() = runTest {
        val read = assertIs<Result.Ok<*>>(session.read())
        assertTrue(read.data.toString().contains("AcervoRows"))
        assertNull(memory.rows)
    }

    @Test
    fun theFirstWriteMakesTheCatalog() = runTest {
        assertIs<Result.Ok<*>>(session.changing { insertBook(BOOK) })
        assertEquals(listOf(BOOK), memory.rows?.books)
    }

    @Test
    fun aReadOnlyFolderRefusesToWrite() = runTest {
        writable = false
        val failure = assertIs<Result.Fail>(session.changing { insertBook(BOOK) })
        assertEquals(ErrorCode.VALIDATION_ERROR, failure.error.code)
        assertNull(memory.rows)
    }

    @Test
    fun aFailedWriteKeepsNothing() = runTest {
        session.changing { insertBook(BOOK) }
        memory.failWrites = true
        assertIs<Result.Fail>(session.changing { insertBook(BOOK.copy(uid = "b2")) })
        assertEquals(listOf(BOOK), memory.rows?.books)
    }

    @Test
    fun aNewerCatalogIsRefusedUntouched() = runTest {
        session.changing { insertBook(BOOK) }
        memory.applied = listOf(ACERVO_MIGRATION, "a9")
        val reopened = AcervoSession(AcervoDatabase(memory, "dir", listOf(ACERVO_MIGRATION)) { 1_000L }, { 1_000L }) {
            writable
        }
        val failure = assertIs<Result.Fail>(reopened.read())
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, failure.error.code)
        assertEquals(0, memory.migrated)
    }

    @Test
    fun anOlderCatalogIsUpdatedWithACopyOnlyWhenItMayBeWritten() = runTest {
        session.changing { insertBook(BOOK) }
        val newer = AcervoSession(
            AcervoDatabase(memory, "dir", listOf(ACERVO_MIGRATION, "a1")) { 1_000L },
            { 1_000L },
        ) { writable }
        writable = false
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, assertIs<Result.Fail>(newer.read()).error.code)
        assertEquals(0, memory.migrated)
        assertTrue(memory.copies.isEmpty())
        writable = true
        assertIs<Result.Ok<*>>(newer.read())
        assertEquals(1, memory.migrated)
        assertEquals(listOf("before-a1"), memory.copies)
        assertFalse(memory.rows == null)
    }
}
