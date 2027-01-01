/*
 * Filename: PlanningExchangeTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.ExchangingStore
import com.luk3rr.mind.core.sync.Merged
import com.luk3rr.mind.core.sync.Restoration
import com.luk3rr.mind.core.sync.RestoreRefusal
import com.luk3rr.mind.data.BundledStoreFactory
import com.luk3rr.mind.data.GeneratedMigrations
import com.luk3rr.mind.data.PLANNING_TABLES
import com.luk3rr.mind.data.SYNC_BACKUPS
import com.luk3rr.mind.data.migrateDatabase
import com.luk3rr.mind.data.planningDb
import com.luk3rr.mind.data.scratchFolder
import com.luk3rr.mind.data.texts
import com.luk3rr.mind.data.writableDriver
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SEEDS = 24
private const val STEPS = 100
private const val EXCHANGE_ONE_IN = 8
private const val MAX_ROUNDS = 20
private const val APPLIED_AT = "2026-03-10T12:00:00.000Z"
private const val AT = "'$APPLIED_AT'"

private fun setting(name: String, otherwise: Int) = System.getenv(name)?.toIntOrNull() ?: otherwise

/** A fictitious planning in a data folder of its own, with its own writer and clock. */
private class Planner(root: File, val name: String) {
    val dir = File(root, name)
    var now = START
    private val factory = BundledStoreFactory { now }
    private var made = 0

    init {
        dir.mkdirs()
        runBlocking { factory.createPlanning(dir.path, APPLIED_AT) }
    }

    fun <T> exchange(block: (ChangeLog) -> T): T = runBlocking {
        factory.openPlanning(dir.path, writable = true).use { (it as ExchangingStore).exchanging(block) }
    }

    /** Writes as the app does: the statements are changes of this device, at its time. */
    fun sql(vararg statements: String) {
        exchange { it.head() }
        now += 1_000
        writableDriver(File(dir, "planning.db").path).use { driver ->
            driver.execute(null, "UPDATE writer SET now_ms = $now", 0)
            statements.forEach { driver.execute(null, it, 0) }
        }
    }

    fun texts(query: String): List<String?> = planningDb(dir) { database -> database.texts(query).map { it[0] } }

    fun pull(other: Planner): Merged {
        val mine = exchange { it.head() }
        val theirs = other.exchange { it.head() }
        val since = exchange { it.resume(theirs) }
        val batch = other.exchange { it.export(since, mine.writer) }
        val merged = exchange { it.merge(batch) }
        if (merged is Merged.Whole) other.exchange { it.noteSeen(mine.logId, batch.upTo) }
        return merged
    }

    fun content(): List<String> = exchange { it.export(null, "") }.changes
        .map { "${it.entity} ${it.uid} ${it.stamp} ${it.device} ${it.values.toSortedMap()}" }
        .sorted()

    private fun fresh() = "$name-${++made}"

    private fun Random.of(table: String): String? =
        texts("SELECT uid FROM $table WHERE deleted_at IS NULL ORDER BY uid").randomOrNull(this)

    /** One thing a person does, drawn at random among those that make sense in this copy. */
    @Suppress("CyclomaticComplexMethod") // a flat list of the things a person does
    fun act(random: Random) {
        val subject = random.of("subject")
        val lane = random.of("lane")
        val task = random.of("task")
        val marker = random.of("marker")
        val word = "w${random.nextInt(50)}"
        when (random.nextInt(12)) {
            0 -> fresh().let {
                sql("INSERT INTO subject (uid, title, rank, created_at) VALUES ('$it', '$word', '$word', $AT)")
            }

            1 -> subject?.let {
                sql(
                    "INSERT INTO lane (uid, subject_uid, title, state, rank, created_at) VALUES " +
                        "('${fresh()}', '$it', '$word', 'todo', '$word', $AT)",
                )
            }

            2 -> lane?.let {
                sql(
                    "INSERT INTO task (uid, subject_uid, lane_uid, title, rank, created_at) SELECT '${fresh()}', " +
                        "subject_uid, uid, '$word', '$word', $AT FROM lane WHERE uid = '$it'",
                )
            }

            3 -> task?.let { sql("UPDATE task SET title = '$word', description = '$word' WHERE uid = '$it'") }

            4 -> subject?.let { sql("UPDATE subject SET title = '$word', seen_at = $AT WHERE uid = '$it'") }

            5 -> sql("UPDATE queue SET current_uid = ${subject?.let { "'$it'" } ?: "NULL"} WHERE uid = 'queue'")

            6 -> marker?.let { sql("UPDATE marker SET title = '$word' WHERE uid = '$it'") }

            7 -> if (task != null && marker != null) {
                val checked = if (random.nextBoolean()) "NULL" else AT
                sql(
                    "INSERT INTO task_marker (uid, task_uid, marker_uid, created_at, deleted_at) VALUES " +
                        "('$task:$marker', '$task', '$marker', $AT, $checked) " +
                        "ON CONFLICT (uid) DO UPDATE SET deleted_at = excluded.deleted_at",
                )
            }

            8 -> task?.let {
                sql(
                    "INSERT INTO task_tag (uid, task_uid, title, created_at) " +
                        "VALUES ('$it:$word', '$it', '$word', $AT) " +
                        "ON CONFLICT (uid) DO UPDATE SET deleted_at = NULL",
                )
            }

            9 -> task?.let {
                sql(
                    "INSERT INTO task_event (uid, task_uid, at, kind, origin) " +
                        "VALUES ('${fresh()}', '$it', $AT, 'edited', 'manual')",
                )
            }

            else -> {
                val table = listOf("subject", "lane", "task", "marker", "task_tag").random(random)
                random.of(table)?.let { sql("UPDATE $table SET deleted_at = $AT WHERE uid = '$it'") }
            }
        }
    }
}

private fun settle(planners: List<Planner>) {
    repeat(MAX_ROUNDS) {
        var changed = false
        for (one in planners) {
            for (other in planners - one) {
                val merged = one.pull(other)
                check(merged is Merged.Whole) { "left waiting: $merged" }
                changed = changed || merged.applied.isNotEmpty()
            }
        }
        if (!changed) return
    }
    error("the plannings never stopped changing")
}

class PlanningExchangeTest {
    private val root = scratchFolder("mind-planning-exchange")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    @Test
    fun theRulesCoverEverySyncedTableAndColumn() {
        val planner = Planner(root, "schema")
        assertEquals(PLANNING_TABLES.toSet(), PLANNING_RULES.map { it.table }.toSet())
        for (rules in PLANNING_RULES) {
            val columns = planner.texts("SELECT name FROM pragma_table_info('${rules.table}')").toSet()
            assertEquals(columns - "uid", rules.columns.map { it.name }.toSet(), rules.table)
        }
    }

    @Test
    fun threePlanningsEndEqualWhateverIsDoneAndInWhateverOrderTheyMeet() {
        for (seed in 1..setting("MIND_SWEEP_SEEDS", SEEDS)) {
            val folder = File(root, "seed$seed")
            val random = Random(seed)
            val planners = List(3) { Planner(folder, "d$it") }
            repeat(setting("MIND_SWEEP_STEPS", STEPS)) {
                if (random.nextInt(EXCHANGE_ONE_IN) == 0) {
                    val (one, other) = planners.shuffled(random)
                    val merged = one.pull(other)
                    assertTrue(merged is Merged.Whole, "seed $seed: $merged")
                } else {
                    planners.random(random).act(random)
                }
            }
            settle(planners)
            val first = planners.first().content()
            planners.drop(1).forEach { assertEquals(first, it.content(), "seed $seed, ${it.name}") }
            folder.deleteRecursively()
        }
    }

    @Test
    fun whatWasDeletedStaysDeletedAndACopyIsKeptBeforeReplacing() {
        val a = Planner(root, "a")
        val b = Planner(root, "b")
        a.sql("INSERT INTO subject (uid, title, rank, created_at) VALUES ('s', 'Algebra', 'h', $AT)")
        b.pull(a)
        assertTrue(File(b.dir, SYNC_BACKUPS).list().isNullOrEmpty(), "only new rows replace nothing")

        a.sql("UPDATE subject SET deleted_at = $AT WHERE uid = 's'")
        b.now += 100_000
        b.sql("UPDATE subject SET title = 'Algebra again' WHERE uid = 's'")
        settle(listOf(a, b))

        assertEquals(listOf<String?>(APPLIED_AT), b.texts("SELECT deleted_at FROM subject"))
        assertEquals(a.content(), b.content())
        assertTrue(File(b.dir, SYNC_BACKUPS).list().orEmpty().any { it.startsWith("planning-") })
    }

    @Test
    fun aPlanningOfTheEarlierFormatIsBroughtUpToDateWithWhatItHad() = runBlocking {
        val path = File(root, "planning.db").path
        File(path).createNewFile()
        migrateDatabase(path, GeneratedMigrations.planning.dropLast(1), APPLIED_AT)
        writableDriver(path).use {
            it.execute(null, "INSERT INTO subject (uid, title, rank, created_at) VALUES ('s', 'Algebra', 'h', $AT)", 0)
        }
        val before = planningDb(root) { it.texts("SELECT entity, uid, seq, stamp, device FROM change") }

        migrateDatabase(path, GeneratedMigrations.planning, APPLIED_AT)

        assertEquals(before, planningDb(root) { it.texts("SELECT entity, uid, seq, stamp, device FROM change") })
        val store = BundledStoreFactory { START }.openPlanning(root.path, writable = true)
        val batch = store.use { (it as ExchangingStore).exchanging { log -> log.export(null, "") } }
        assertTrue(batch.changes.any { it.entity == "subject" && it.uid == "s" })
    }

    @Test
    fun aLostTaskIsNotBroughtBackUnderALaneThatWasDeleted() {
        val a = Planner(root, "a")
        val b = Planner(root, "b")
        a.sql(
            "INSERT INTO subject (uid, title, rank, created_at) VALUES ('s', 'Algebra', 'h', $AT)",
            "INSERT INTO lane (uid, subject_uid, title, state, rank, created_at) " +
                "VALUES ('l', 's', 'A fazer', 'todo', 'h', $AT)",
            "INSERT INTO task (uid, subject_uid, lane_uid, title, rank, created_at) " +
                "VALUES ('t', 's', 'l', 'Listas', 'h', $AT)",
        )
        b.pull(a)
        b.sql("UPDATE task SET title = 'Listas do b' WHERE uid = 't'")
        a.now += 100_000
        a.sql("UPDATE task SET title = 'Listas do a' WHERE uid = 't'")
        settle(listOf(a, b))
        val holder = listOf(a, b).first { it.exchange { log -> log.lost() }.isNotEmpty() }
        val lost = holder.exchange { it.lost() }.single()
        holder.sql("UPDATE lane SET deleted_at = $AT WHERE uid = 'l'")
        val before = holder.content()

        val refused = holder.exchange { it.restore("task", "t", lost.replacedAtMs) }

        assertEquals(Restoration.Refused(RestoreRefusal.PARENT, "A fazer"), refused)
        assertEquals(before, holder.content())
    }
}
