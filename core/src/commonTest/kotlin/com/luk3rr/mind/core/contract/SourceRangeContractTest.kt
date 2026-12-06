/*
 * Filename: SourceRangeContractTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.contract

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

/** The last page of a source is optional, so what was written before it existed is still valid. */
class SourceRangeContractTest {
    @Test
    fun anInputWithoutALastPageStillDecodes() {
        val old = """{"workspaceId":1,"materialId":2,"page":3,"text":"trecho"}"""
        val decoded = assertIs<Result.Ok<ResolveSourceInput>>(Contract.decode(ResolveSourceInput.serializer(), old))
        assertNull(decoded.data.lastPage)
        val source = """{"materialId":2,"page":3,"quote":"trecho"}"""
        assertNull(assertIs<Result.Ok<ItemSource>>(Contract.decode(ItemSource.serializer(), source)).data.lastPage)
    }

    @Test
    fun aRangeKeepsTheLastPageAndRefusesOneBeforeTheFirst() {
        val range = ItemSource(2, 3, "trecho", lastPage = 4)
        assertEquals(4, range.lastPage)
        assertFailsWith<IllegalArgumentException> { ItemSource(2, 3, "trecho", lastPage = 2) }
        assertFailsWith<IllegalArgumentException> { ResolveSourceInput(1, 2, null, "trecho", lastPage = 2) }
    }
}
