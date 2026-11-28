/*
 * Filename: QueuePerformanceTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.contract.MixBy
import com.luk3rr.mind.core.contract.MixRequest
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyNextInput
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.KnownMigrations
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val ITEMS = 10_000
private const val REVIEWED = 6_000
private const val LEARNING = 300
private const val RUNS = 7
private const val QUEUE_LIMIT_MS = 300
private const val RATE_LIMIT_MS = 100

private val KNOWN =
    KnownMigrations(
        app = GeneratedMigrations.app.map { it.id },
        workspace = GeneratedMigrations.workspace.map { it.id },
    )

/** The frozen study workspace plus ten thousand invented cards, most of them already studied. */
private fun bigWorkspace(): File {
    val dir = copyFixtureDataDir("study", "study")
    File(dir, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
    val connection = BundledSQLiteDriver().open(File(dir, "workspaces/study/workspace.db").absolutePath)
    connection.execSQL("BEGIN")
    connection.prepare(
        "INSERT INTO item (run_id, kind, subtype, payload_json, status, topic_id, source_title, " +
            "created_at, approved_at) " +
            "VALUES (?, 'card', 'qa', ?, 'approved', ?, 'Invented', '2026-03-01T00:00:00.000Z', ?)",
    ).use { insert ->
        for (number in 1..ITEMS) {
            insert.bindLong(1, 1L + number % 2)
            insert.bindText(2, """{"front":"Card $number","back":"Answer $number"}""")
            insert.bindLong(3, 1L + number % 2)
            insert.bindText(4, "2026-03-0${1 + number % 9}T00:00:00.000Z")
            insert.step()
            insert.reset()
        }
    }
    val fsrs = """{"due":"2026-03-10T10:00:00.000Z","stability":10,"difficulty":5,"scheduled_days":10,""" +
        """"reps":3,"lapses":0,"learning_steps":0,"state":2,"last_review":"2026-02-28T10:00:00.000Z"}"""
    connection.prepare(
        "INSERT OR REPLACE INTO card_state (item_id, fsrs_json, due, state, reps, lapses, updated_at) " +
            "SELECT id, ?, strftime('%Y-%m-%dT%H:%M:%f', '2026-03-10T10:00:00', (id % 40 - 20) || ' hours') || 'Z', " +
            "CASE WHEN id % ? = 0 THEN 1 ELSE 2 END, 3, 0, '2026-03-01T00:00:00.000Z' " +
            "FROM item WHERE id > 42 AND id <= 42 + ?",
    ).use { insert ->
        insert.bindText(1, fsrs)
        insert.bindLong(2, (REVIEWED / LEARNING).toLong())
        insert.bindLong(3, REVIEWED.toLong())
        insert.step()
    }
    connection.execSQL("COMMIT")
    connection.close()
    return dir
}

private fun median(values: List<Long>): Long = values.sorted()[values.size / 2]

private inline fun timed(block: () -> Unit): Long {
    val start = System.nanoTime()
    block()
    return (System.nanoTime() - start) / 1_000_000
}

class QueuePerformanceTest {
    @Test
    fun theQueueTheNextCardAndARatingAreQuickWithTenThousandCards() = runBlocking {
        val core = DefaultCoreApi(BundledStoreFactory(), bigWorkspace().absolutePath, KNOWN, { 0 }) { NOW }
        check(core.openWorkspace(1) is Result.Ok)
        val study = core.study
        // The first run warms the JVM up; the median of the others is what counts.
        val today = List(RUNS) { timed { runBlocking { study.today(StudyTodayInput(1)) } } }.drop(1)
        val next = List(RUNS) { timed { runBlocking { study.next(StudyNextInput(1)) } } }.drop(1)
        val mixed = List(RUNS) {
            timed { runBlocking { study.next(StudyNextInput(1, mix = MixRequest(MixBy.TOPIC, null))) } }
        }.drop(1)
        val rate = mutableListOf<Long>()
        repeat(RUNS) { n -> rate += timed { runBlocking { study.rate(StudyRateInput(1, 100 + n, 3)) } } }
        println(
            "10k cards: today ${median(
                today,
            )} ms, next ${median(next)} ms, next mixed ${median(mixed)} ms, rate ${median(rate.drop(1))} ms",
        )
        assertTrue(median(today) < QUEUE_LIMIT_MS, "today took ${median(today)} ms")
        assertTrue(median(next) < QUEUE_LIMIT_MS, "next took ${median(next)} ms")
        assertTrue(median(mixed) < QUEUE_LIMIT_MS, "next mixed took ${median(mixed)} ms")
        assertTrue(median(rate.drop(1)) < RATE_LIMIT_MS, "rate took ${median(rate.drop(1))} ms")
        core.close()
    }
}
