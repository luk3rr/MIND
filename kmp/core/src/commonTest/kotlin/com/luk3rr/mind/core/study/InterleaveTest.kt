/*
 * Filename: InterleaveTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.contract.MixBy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private data class Entry(val name: String, val topic: Int?)

private fun key(entry: Entry) = mixKeyOf(MixBy.TOPIC, entry.topic, null)

class InterleaveTest {
    private val items = listOf(Entry("a1", 1), Entry("a2", 1), Entry("b1", 2), Entry("c1", 3), Entry("n1", null))

    @Test
    fun theKeyNamesTheTopicTheMaterialOrNothing() {
        assertEquals("t:4", mixKeyOf(MixBy.TOPIC, 4, 9))
        assertEquals("m:9", mixKeyOf(MixBy.MATERIAL, 4, 9))
        assertEquals("none", mixKeyOf(MixBy.TOPIC, null, 9))
        assertEquals("none", mixKeyOf(MixBy.MATERIAL, 4, null))
    }

    @Test
    fun theRotationStartsWithTheFirstGroupAndTakesTheFirstItemOfEach() {
        assertEquals("a1", pick(items, ::key, null)?.name)
        assertEquals("b1", pick(items, ::key, "t:1")?.name)
        assertEquals("c1", pick(items, ::key, "t:2")?.name)
        assertEquals("n1", pick(items, ::key, "t:3")?.name)
    }

    @Test
    fun theGroupWithoutAKeyComesLastAndTheRotationGoesBackToTheFirst() {
        assertEquals("a1", pick(items, ::key, "none")?.name)
        assertEquals("a1", pick(items.filter { it.topic == 1 }, ::key, "t:1")?.name)
    }

    @Test
    fun groupsAreOrderedByTheirNumberNotTheirText() {
        val many = listOf(Entry("ten", 10), Entry("two", 2), Entry("nine", 9))
        assertEquals("two", pick(many, ::key, null)?.name)
        assertEquals("nine", pick(many, ::key, "t:2")?.name)
        assertEquals("ten", pick(many, ::key, "t:9")?.name)
    }

    @Test
    fun anEmptyListHasNothingToPick() {
        assertNull(pick(emptyList<Entry>(), ::key, null))
    }

    @Test
    fun aKeyThatIsNotWellFormedActsLikeTheTypeScriptCoreDoes() {
        // "1" has no number after the prefix: it counts as 0, so every group is after it.
        assertEquals("a1", pick(items, ::key, "1")?.name)
        // Text that is no number is after no numbered group; only the group without a key counts as after it.
        assertEquals("n1", pick(items, ::key, "t:x")?.name)
        assertEquals("a1", pick(items.filter { it.topic != null }, ::key, "t:x")?.name)
    }
}
