/*
 * Filename: MaterialFilterTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.contract.AnalysisInfo
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.SubjectInfo
import com.luk3rr.mind.core.contract.SubjectSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

private fun material(id: Int, vararg tags: String) = MaterialView(
    id, "M$id", "text", "a.txt", "indexed", null, null, null, null, null, null, "2026-03-10T15:00:00.000Z", null,
    SubjectInfo("M$id", SubjectSource.TITLE, null, null), AnalysisInfo(AnalysisState.NONE, null, null, null, null),
    null, 1, tags = tags.toList(),
)

private val LIST = listOf(
    material(1),
    material(2, "Exam"),
    material(3, "exam", "list"),
    material(4, "list"),
)

private fun ids(filter: MaterialFilter) = LIST.filteredBy(filter).map { it.id }

class MaterialFilterTest {
    @Test
    fun noFilterKeepsEveryMaterialAndTheSameList() {
        assertFalse(MaterialFilter().active)
        assertSame(LIST, LIST.filteredBy(MaterialFilter()))
    }

    @Test
    fun tagsAreComparedWithoutCaseAndAllOfThemAreNeeded() {
        assertEquals(listOf(2, 3), ids(MaterialFilter(tags = setOf("EXAM"))))
        assertEquals(listOf(3), ids(MaterialFilter(tags = setOf("exam", "List"))))
        assertEquals(emptyList(), ids(MaterialFilter(tags = setOf("exam", "missing"))))
    }

    @Test
    fun theReadFilterShowsOnlyPdfsAndAddsUpWithTheTags() {
        val list = listOf(
            material(1).copy(kind = "pdf", read = true),
            material(2, "exam").copy(kind = "pdf"),
            material(3, "exam"),
            material(4, "exam").copy(kind = "pdf", read = true),
        )
        fun ids(filter: MaterialFilter) = list.filteredBy(filter).map { it.id }
        assertEquals(listOf(1, 4), ids(MaterialFilter(read = ReadFilter.READ)))
        assertEquals(listOf(2), ids(MaterialFilter(read = ReadFilter.UNREAD)))
        assertEquals(listOf(4), ids(MaterialFilter(tags = setOf("Exam"), read = ReadFilter.READ)))
        assertEquals(listOf(1, 2, 3, 4), ids(MaterialFilter()))
    }
}
