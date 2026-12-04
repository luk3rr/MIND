/*
 * Filename: planning/RanksTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RanksTest {
    @Test
    fun aRankAlwaysFitsBetweenItsNeighbours() {
        val random = Random(1)
        val ranks = mutableListOf<String>()
        repeat(2_000) {
            val at = random.nextInt(ranks.size + 1)
            val low = ranks.getOrNull(at - 1)
            val high = ranks.getOrNull(at)
            val rank = Ranks.between(low, high)
            assertTrue(low == null || low < rank, "$low < $rank")
            assertTrue(high == null || rank < high, "$rank < $high")
            assertTrue(!rank.endsWith('a'), rank)
            ranks.add(at, rank)
        }
        assertEquals(ranks.sorted(), ranks)
    }

    @Test
    fun addingAlwaysAtTheStartOrTheEndKeepsRanksShort() {
        var first = Ranks.between(null, null)
        var last = first
        repeat(200) {
            first = Ranks.between(null, first)
            last = Ranks.between(last, null)
        }
        assertTrue(first.length <= 60 && last.length <= 60, "$first $last")
    }

    @Test
    fun thereIsNoRankBetweenEqualOrSwappedOnes() {
        assertFailsWith<IllegalArgumentException> { Ranks.between("n", "n") }
        assertFailsWith<IllegalArgumentException> { Ranks.between("t", "n") }
    }
}
