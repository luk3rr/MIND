/*
 * Filename: ConvergenceSpikeTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SEEDS = 60
private const val STEPS = 150
private const val EXCHANGE_ONE_IN = 8
private const val WAYS = 5
private const val START = 1_800_000_000_000L
private const val STEP_MILLIS = 60_000L

private fun assertSound(replica: Replica, ledger: Ledger, where: String) {
    assertEquals("ok", replica.db.value("PRAGMA integrity_check"), where)
    assertEquals(emptyList(), replica.db.rows("PRAGMA foreign_key_check"), where)
    assertEquals(emptySet(), ledger.items - replica.db.uids("item").toSet(), "$where: items lost")
    val reviews = replica.db.uids("review_log").toSet()
    assertEquals(emptySet(), ledger.reviews - reviews, "$where: reviews lost")
    assertEquals(emptySet(), reviews - ledger.reviews, "$where: reviews back")
}

/** Random work on both devices, with [exchange] now and then; at the end both must hold the same. */
private fun converges(seed: Int, exchange: (Random, Replica, Replica) -> Unit) = twoDevices { pc, tablet ->
    val random = Random(seed)
    val ledger = Ledger().also { it.note(pc.db) }
    repeat(STEPS) { step ->
        listOf(pc, tablet).forEach { it.timeIs(START + step * STEP_MILLIS) }
        val (one, other) = listOf(pc, tablet).shuffled(random)
        if (random.nextInt(EXCHANGE_ONE_IN) == 0) exchange(random, one, other)
        one.work(random, "s$seed-$step", ledger)
    }
    settle(pc, tablet)
    assertConverged(pc, tablet, "seed $seed")
    listOf(pc, tablet).forEach { assertSound(it, ledger, "seed $seed, ${it.device}") }
}

/**
 * The seeds are fixed, so a run is repeated exactly. A sweep of 1000 seeds of 200 steps found no divergence with
 * whole exchanges; with exchanges applied in part or replayed late, a few in a thousand still differ (see the study).
 */
class ConvergenceSpikeTest {
    @Test
    fun randomWorkWithWholeExchangesConverges() = repeat(SEEDS) { seed ->
        converges(seed) { _, one, other -> one.pull(other) }
    }

    @Test
    fun randomWorkWithCutRepeatedAndLateExchangesConverges() = repeat(SEEDS) { seed ->
        val sent = mutableMapOf<String, MutableList<List<Change>>>()
        converges(seed) { random, one, other ->
            val late = sent.getOrPut(one.device) { mutableListOf() }
            val now = one.pending(other).also { late.add(it) }
            when (random.nextInt(WAYS)) {
                // Cut in the middle.
                0 -> one.db.merge(now.take(random.nextInt(now.size + 1)))

                // Some of it, in any order.
                1 -> one.db.merge(now.shuffled(random).take(random.nextInt(now.size + 1)))

                // All of an older exchange again.
                2 -> one.db.merge(late.random(random))

                else -> one.pull(other)
            }
        }
    }
}
