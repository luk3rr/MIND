/*
 * Filename: LiveConvergenceTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val HOUR_MS = 60 * 60_000L

private const val SWEEP_SEEDS = 40
private const val SWEEP_STEPS = 150
private const val SWEEP_KEYS = 6
private const val SWEEP_LONGEST_WAIT_MS = 15_000

/** Environment variables widen the sweep by hand: `MIND_SWEEP_SEEDS=1000 MIND_SWEEP_STEPS=400`. */
private fun sweepSetting(name: String, otherwise: Int) = System.getenv(name)?.toIntOrNull() ?: otherwise

/**
 * Random histories with fixed seeds over the live exchange: devices write the same few rows, come and go, pause and
 * resume, lose the network and ask for exchanges, in any order. Once everything is back, they hold the same rows.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveConvergenceTest {
    private fun sweep(devices: Int) {
        val seeds = sweepSetting("MIND_SWEEP_SEEDS", SWEEP_SEEDS)
        val steps = sweepSetting("MIND_SWEEP_STEPS", SWEEP_STEPS)
        val failures = (1..seeds).mapNotNull { seed ->
            runCatching { run(seed, devices, steps) }.exceptionOrNull()?.let { seed to it }
        }
        println("live convergence: $devices devices, $seeds seeds of $steps steps, ${failures.size} failed")
        assertEquals(emptyList(), failures.map { it.first }, failures.firstOrNull()?.second?.message.orEmpty())
    }

    private fun run(seed: Int, devices: Int, steps: Int) = runTest {
        val trio = Trio(this).setUp()
        val nodes = listOf(trio.a, trio.b, trio.c).take(devices)
        val random = Random(seed)
        repeat(steps) { step ->
            val node = nodes[random.nextInt(devices)]
            when (random.nextInt(ACTIONS)) {
                0, 1, 2 -> {
                    trio.world.nowMs += 1
                    trio.write(node, "row-${random.nextInt(SWEEP_KEYS)}", "seed$seed-step$step")
                }

                3 -> trio.sees(node, nodes[random.nextInt(devices)].takeIf { it != node } ?: nodes.first { it != node })

                4 -> node.engine.setPaused(!node.state.paused())

                5 -> trio.world.unreachable = !trio.world.unreachable

                6 -> runCatching { node.engine.syncNow() }

                else -> Unit
            }
            advanceTimeBy(random.nextInt(SWEEP_LONGEST_WAIT_MS).toLong())
            runCurrent()
        }
        trio.world.unreachable = false
        nodes.forEach { it.engine.setPaused(false) }
        repeat(2) {
            for (one in nodes) for (other in nodes) if (one != other) trio.sees(one, other)
            advanceTimeBy(HOUR_MS)
            runCurrent()
        }
        val first = trio.log(nodes.first()).content()
        assertTrue(first.size > 1 && trio.world.pulls.isNotEmpty(), "seed $seed: nothing was exchanged")
        nodes.drop(1).forEach { assertEquals(first, trio.log(it).content(), "seed $seed, ${it.name}") }
    }

    @Test
    fun twoDevicesEndWithTheSameRows() = sweep(2)

    @Test
    fun threeDevicesEndWithTheSameRows() = sweep(3)

    private companion object {
        const val ACTIONS = 8
    }
}
