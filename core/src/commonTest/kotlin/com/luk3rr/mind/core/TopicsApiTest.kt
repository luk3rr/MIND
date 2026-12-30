/*
 * Filename: TopicsApiTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicDeleteInput
import com.luk3rr.mind.core.contract.TopicMergeInput
import com.luk3rr.mind.core.contract.TopicRenameInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.store.ItemDetail
import com.luk3rr.mind.core.study.MemoryWorkspace
import com.luk3rr.mind.core.study.MemoryWorkspace.PracticeItem
import com.luk3rr.mind.core.text.collapseSpaces
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private fun item(id: Int, topic: Int?, kind: String = "question", status: String = "approved") = PracticeItem(
    ItemDetail(id, 1, kind, "qa", "{}", status, null, "Notes", null, "", null, null, topic),
    topicId = topic,
)

private fun workspace() = MemoryWorkspace().apply {
    topics = mapOf(1 to "Biology", 2 to "physics", 3 to "Chemistry")
    practiceItems = listOf(item(1, 1), item(2, 1, "card"), item(3, 2), item(4, 3), item(5, 3, status = "draft"))
}

class TopicsApiTest {
    @Test
    fun theTopicsAreListedByNameWithTheApprovedItemsTheyHold() = runTest {
        val topics = openCore(workspace()).topics.list(WorkspaceOnlyInput(1)).data().topics
        assertEquals(listOf("Biology", "Chemistry", "physics"), topics.map { it.name })
        assertEquals(listOf(1, 0, 0), topics.map { it.cards })
        assertEquals(listOf(1, 1, 1), topics.map { it.questions })
    }

    @Test
    fun renamingCleansTheNameAndRefusesEmptyOnesUnknownTopicsAndNamesInUse() = runTest {
        val memory = workspace()
        val topics = openCore(memory).topics
        val empty = assertIs<Result.Fail>(topics.rename(TopicRenameInput(1, 1, "   ")))
        assertEquals("O nome do tópico não pode ser vazio.", empty.error.message)
        assertEquals(
            ErrorCode.TOPIC_NOT_FOUND,
            assertIs<Result.Fail>(topics.rename(TopicRenameInput(1, 9, "X"))).error.code,
        )
        val taken = assertIs<Result.Fail>(topics.rename(TopicRenameInput(1, 1, "PHYSICS")))
        assertEquals("Nome já em uso.", taken.error.fields?.single()?.message)
        assertEquals("Organic Chemistry", topics.rename(TopicRenameInput(1, 3, "  Organic \n Chemistry ")).data().name)
        assertEquals(80, topics.rename(TopicRenameInput(1, 3, "x".repeat(120))).data().name.length)
        assertEquals("Biology", topics.rename(TopicRenameInput(1, 1, "Biology")).data().name)
    }

    @Test
    fun mergingMovesTheItemsAndRemovesTheSourceTopic() = runTest {
        val memory = workspace()
        val topics = openCore(memory).topics
        assertEquals(
            "Escolha dois tópicos diferentes para mesclar.",
            assertIs<Result.Fail>(topics.merge(TopicMergeInput(1, 1, 1))).error.message,
        )
        assertEquals(
            ErrorCode.TOPIC_NOT_FOUND,
            assertIs<Result.Fail>(topics.merge(TopicMergeInput(1, 9, 1))).error.code,
        )
        assertEquals(
            ErrorCode.TOPIC_NOT_FOUND,
            assertIs<Result.Fail>(topics.merge(TopicMergeInput(1, 1, 9))).error.code,
        )
        val merged = topics.merge(TopicMergeInput(1, 3, 1)).data()
        assertEquals("Biology", merged.name)
        assertEquals(2, merged.questions)
        assertEquals(setOf(1, 2), memory.topics.keys)
    }

    @Test
    fun deletingAtopicLeavesItsItemsWithoutOne() = runTest {
        val memory = workspace()
        val topics = openCore(memory).topics
        assertEquals(ErrorCode.TOPIC_NOT_FOUND, assertIs<Result.Fail>(topics.delete(TopicDeleteInput(1, 9))).error.code)
        topics.delete(TopicDeleteInput(1, 2)).data()
        assertEquals(setOf(1, 3), memory.topics.keys)
        assertEquals(null, memory.practiceItems.first { it.detail.id == 3 }.topicId)
    }

    @Test
    fun spacesCollapseTheWayJavaScriptDoes() {
        assertEquals("a b c", collapseSpaces("  a \t b  c "))
        assertEquals("", collapseSpaces(" \n "))
        assertEquals("já", collapseSpaces("já"))
    }

    @Test
    fun topicsThatStartWithANumberAreListedByItsValue() = runTest {
        val memory = MemoryWorkspace().apply { topics = mapOf(1 to "10. Dez", 2 to "1. Um", 3 to "2. Dois") }
        val listed = openCore(memory).topics.list(WorkspaceOnlyInput(1)).data().topics
        assertEquals(listOf("1. Um", "2. Dois", "10. Dez"), listed.map { it.name })
    }
}
