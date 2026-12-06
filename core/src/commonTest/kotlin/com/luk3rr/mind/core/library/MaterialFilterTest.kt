/*
 * Filename: MaterialFilterTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.contract.AnalysisInfo
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.FolderChoice
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.SubjectInfo
import com.luk3rr.mind.core.contract.SubjectSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

private fun material(id: Int, folderId: Int?, vararg tags: String) = MaterialView(
    id, "M$id", "text", "a.txt", "indexed", null, null, null, null, null, null, "2026-03-10T15:00:00.000Z", null,
    SubjectInfo("M$id", SubjectSource.TITLE, null, null), AnalysisInfo(AnalysisState.NONE, null, null, null, null),
    null, 1, folderId = folderId, tags = tags.toList(),
)

private val LIST = listOf(
    material(1, null),
    material(2, 7, "Exam"),
    material(3, 7, "exam", "list"),
    material(4, 8, "list"),
)

private fun ids(filter: MaterialFilter) = LIST.filteredBy(filter).map { it.id }

class MaterialFilterTest {
    @Test
    fun noFilterKeepsEveryMaterialAndTheSameList() {
        assertFalse(MaterialFilter().active)
        assertSame(LIST, LIST.filteredBy(MaterialFilter()))
    }

    @Test
    fun aFolderKeepsItsMaterialsAndNoFolderKeepsTheOnesOutOfAny() {
        assertEquals(listOf(2, 3), ids(MaterialFilter(FolderChoice(7))))
        assertEquals(listOf(1), ids(MaterialFilter(FolderChoice(none = true))))
        assertEquals(emptyList(), ids(MaterialFilter(FolderChoice(9))))
    }

    @Test
    fun tagsAreComparedWithoutCaseAndAllOfThemAreNeeded() {
        assertEquals(listOf(2, 3), ids(MaterialFilter(tags = setOf("EXAM"))))
        assertEquals(listOf(3), ids(MaterialFilter(tags = setOf("exam", "List"))))
        assertEquals(emptyList(), ids(MaterialFilter(tags = setOf("exam", "missing"))))
    }

    @Test
    fun theFolderAndTheTagsCombineWithAnd() {
        assertEquals(listOf(3), ids(MaterialFilter(FolderChoice(7), setOf("list"))))
        assertEquals(emptyList(), ids(MaterialFilter(FolderChoice(8), setOf("exam"))))
        assertTrue(MaterialFilter(FolderChoice(8), setOf("list")).matches(LIST[3]))
    }
}
