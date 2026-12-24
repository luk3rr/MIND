/*
 * Filename: ConvergenceTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import com.luk3rr.mind.core.sync.Merged
import com.luk3rr.mind.data.scratchFolder
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SEEDS = 24
private const val STEPS = 120

/** One step in this many is an exchange between two devices drawn at random. */
private const val EXCHANGE_ONE_IN = 8

/**
 * Environment variables that change the size of the sweeps: wider by hand (`MIND_SWEEP_SEEDS=1000
 * MIND_SWEEP_STEPS=200`), fewer seeds on the Windows job of the CI.
 */
private fun setting(name: String, otherwise: Int) = System.getenv(name)?.toIntOrNull() ?: otherwise

/** What the app shows, told by global identifiers, so copies with other local numbers can be compared. */
private val SHOWN = listOf(
    "SELECT uid, title FROM live_material ORDER BY uid",
    "SELECT i.uid, i.payload_json, i.status, t.uid, c.uid, o.uid, r.uid FROM live_item i " +
        "LEFT JOIN topic t ON t.id = i.topic_id LEFT JOIN chunk c ON c.id = i.chunk_id " +
        "LEFT JOIN item o ON o.id = i.origin_item_id INNER JOIN generation_run r ON r.id = i.run_id ORDER BY i.uid",
    "SELECT uid, name FROM live_topic ORDER BY uid",
    "SELECT i.uid, s.reps, s.due FROM live_card_state s INNER JOIN item i ON i.id = s.item_id ORDER BY i.uid",
    "SELECT uid, rating FROM live_review_log ORDER BY uid",
    "SELECT s.uid, m.uid, t.uid FROM live_study_session s LEFT JOIN material m ON m.id = s.material_id " +
        "LEFT JOIN topic t ON t.id = s.topic_id ORDER BY s.uid",
    "SELECT uid, question FROM live_chat_message ORDER BY uid",
    "SELECT hash FROM live_image ORDER BY hash",
    "SELECT key, value FROM meta ORDER BY key",
    "SELECT k.uid, m.uid, k.data, k.deleted_at IS NULL FROM ink k INNER JOIN material m ON m.id = k.material_id " +
        "ORDER BY k.uid",
)

private const val EVERY_ITEM = "SELECT uid FROM item"
private const val EVERY_REVIEW = "SELECT uid FROM review_log"

/** Taken from a counter instead of chance, in an order that still looks random, so that a seed repeats. */
private const val COUNTED = "(SELECT printf('%08x', (n * 2654435761 + unicode(substr(w.device, -1)) * 40503) " +
    "% 4294967296) || w.device || n FROM identifiers, writer w)"

private const val RANDOM = "lower(hex(randomblob(16)))"

/** Rewrites the triggers that name new rows, so that who wins by identifier does not change between runs. */
private fun Replica.countIdentifiers() {
    val triggers = texts(
        "SELECT name FROM sqlite_master WHERE type = 'trigger' AND sql LIKE '%randomblob%' ORDER BY 1",
    )
    val bodies = triggers.map { name ->
        text("SELECT sql FROM sqlite_master WHERE name = '$name'")
            .replace(RANDOM, COUNTED)
            .replaceFirst("BEGIN", "BEGIN UPDATE identifiers SET n = n + 1;")
    }
    sql("CREATE TABLE identifiers (n integer NOT NULL)", "INSERT INTO identifiers VALUES (0)")
    triggers.zip(bodies).forEach { (name, body) -> sql("DROP TRIGGER $name", body) }
}

/** One random history of [devices] copies of a workspace; fails naming the seed when they do not end equal. */
private fun run(seed: Int, devices: Int, steps: Int) {
    val root = scratchFolder("mind-random")
    try {
        val random = Random(seed)
        val base = Replica(root, "base").also {
            it.countIdentifiers()
            it.study("Shared")
        }
        val replicas = List(devices) { Replica(root, "d$it", base.database) }
        val work = replicas.map { RandomWork(it, random) }
        repeat(steps) {
            if (random.nextInt(EXCHANGE_ONE_IN) == 0) {
                val one = random.nextInt(devices)
                val other = (one + 1 + random.nextInt(devices - 1)) % devices
                val merged = replicas[one].pull(replicas[other])
                assertTrue(merged is Merged.Whole, "seed $seed: $merged")
            } else {
                work[random.nextInt(devices)].act()
            }
        }
        val items = replicas.flatMap { it.texts(EVERY_ITEM) }.toSet()
        val reviews = replicas.flatMap { it.texts(EVERY_REVIEW) }.toSet()
        settle(*replicas.toTypedArray())
        val first = replicas.first()
        replicas.drop(1).forEach { other ->
            val mine = first.content()
            val theirs = other.content()
            assertTrue(
                mine == theirs,
                "seed $seed, ${other.device}\nonly first: ${mine - theirs.toSet()}\n" +
                    "only other: ${theirs - mine.toSet()}",
            )
            SHOWN.forEach { assertEquals(first.texts(it), other.texts(it), "seed $seed, ${other.device}: $it") }
        }
        assertEquals(items, first.texts(EVERY_ITEM).toSet(), "seed $seed lost items")
        assertEquals(reviews, first.texts(EVERY_REVIEW).toSet(), "seed $seed lost reviews")
        replicas.forEach {
            it.sql("INSERT INTO chunk_fts(chunk_fts, rank) VALUES ('integrity-check', 1)")
            assertEquals(emptyList(), it.texts("PRAGMA foreign_key_check"), "seed $seed")
        }
    } finally {
        root.deleteRecursively()
    }
}

/** Random histories with fixed seeds: whatever was done and in whatever order the devices met, they end equal. */
class ConvergenceTest {
    private fun sweep(devices: Int) {
        val seeds = setting("MIND_SWEEP_SEEDS", SEEDS)
        val steps = setting("MIND_SWEEP_STEPS", STEPS)
        val failures = (1..seeds).mapNotNull { seed ->
            runCatching { run(seed, devices, steps) }.exceptionOrNull()?.let { seed to it }
        }
        println("convergence: $devices devices, $seeds seeds of $steps steps, ${failures.size} failed")
        assertEquals(
            emptyList(),
            failures.map { it.first },
            failures.firstOrNull()?.second?.message.orEmpty().take(MESSAGE),
        )
    }

    @Test
    fun twoDevicesConverge() = sweep(devices = 2)

    @Test
    fun threeDevicesConverge() = sweep(devices = 3)

    private companion object {
        const val MESSAGE = 3_000
    }
}
