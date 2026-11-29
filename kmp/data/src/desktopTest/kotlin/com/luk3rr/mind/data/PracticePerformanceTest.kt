/*
 * Filename: PracticePerformanceTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.contract.MixBy
import com.luk3rr.mind.core.contract.MixRequest
import com.luk3rr.mind.core.contract.PracticeAnswerInput
import com.luk3rr.mind.core.contract.PracticeCountsInput
import com.luk3rr.mind.core.contract.PracticeNextInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.KnownMigrations
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val QUESTIONS = 10_000
private const val ANSWERED = 6_000
private const val RUNS = 7
private const val QUEUE_LIMIT_MS = 300
private const val ANSWER_LIMIT_MS = 100
private const val FIRST_NEW_ID = 1_000

private val KNOWN =
    KnownMigrations(
        app = GeneratedMigrations.app.map { it.id },
        workspace = GeneratedMigrations.workspace.map { it.id },
    )

/** The practice workspace plus ten thousand invented approved questions, six thousand of them already answered. */
private fun bigWorkspace(): File {
    val dir = copyFixtureDataDir("practice", "study")
    File(dir, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
    val connection = BundledSQLiteDriver().open(File(dir, "workspaces/study/workspace.db").absolutePath)
    connection.execSQL("BEGIN")
    connection.prepare(
        "INSERT INTO item (id, run_id, kind, subtype, payload_json, status, topic_id, source_title, " +
            "created_at, approved_at) " +
            "VALUES (?, ?, 'question', 'multiple_choice', ?, 'approved', ?, 'Invented', " +
            "'2026-03-01T00:00:00.000Z', ?)",
    ).use { insert ->
        for (number in 1..QUESTIONS) {
            insert.bindLong(1, (FIRST_NEW_ID + number).toLong())
            insert.bindLong(2, 1L + number % 2)
            insert.bindText(
                3,
                """{"statement":"Question $number?","options":[{"key":"A","text":"One","why":"No."},""" +
                    """{"key":"B","text":"Two","why":"Yes."}],"answer":"B","explanation":"Because."}""",
            )
            insert.bindLong(4, 1L + number % 3)
            insert.bindText(5, "2026-03-0${1 + number % 9}T00:00:00.000Z")
            insert.step()
            insert.reset()
        }
    }
    connection.prepare(
        "INSERT INTO attempt (item_id, answer, correct, answered_at, day, release_at, seen_at) " +
            "SELECT id, CASE WHEN id % 2 = 0 THEN 'B' ELSE 'A' END, id % 2 = 0, " +
            "'2026-03-09T10:00:00.000Z', '2026-03-09', '2026-03-09T10:00:00.000Z', '2026-03-09T10:00:00.000Z' " +
            "FROM item WHERE id > $FIRST_NEW_ID AND id <= $FIRST_NEW_ID + $ANSWERED",
    ).use { it.step() }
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

class PracticePerformanceTest {
    @Test
    fun theQueueTheNextQuestionAndAnAnswerAreQuickWithTenThousandQuestions() = runBlocking {
        val core = DefaultCoreApi(BundledStoreFactory(), bigWorkspace().absolutePath, KNOWN, { 0 }) { NOW }
        check(core.openWorkspace(1) is Result.Ok)
        val practice = core.practice
        // The first run warms the JVM up; the median of the others is what counts.
        val next = List(RUNS) { timed { runBlocking { practice.next(PracticeNextInput(1)) } } }.drop(1)
        val redo = List(RUNS) { timed { runBlocking { practice.next(PracticeNextInput(1, redo = true)) } } }.drop(1)
        val mixed = List(RUNS) {
            timed {
                runBlocking { practice.next(PracticeNextInput(1, redo = true, mix = MixRequest(MixBy.TOPIC, null))) }
            }
        }.drop(1)
        val counts = List(RUNS) { timed { runBlocking { practice.counts(PracticeCountsInput(1)) } } }.drop(1)
        val answer = mutableListOf<Long>()
        repeat(RUNS) { n ->
            val id = FIRST_NEW_ID + ANSWERED + 1 + n
            answer += timed { runBlocking { practice.answer(PracticeAnswerInput(1, id, "B")) } }
        }
        println(
            "10k questions: next ${median(next)} ms, redo ${median(redo)} ms, mixed ${median(mixed)} ms, " +
                "counts ${median(counts)} ms, answer ${median(answer.drop(1))} ms",
        )
        assertTrue(median(next) < QUEUE_LIMIT_MS, "next took ${median(next)} ms")
        assertTrue(median(redo) < QUEUE_LIMIT_MS, "next with redo took ${median(redo)} ms")
        assertTrue(median(mixed) < QUEUE_LIMIT_MS, "next mixed took ${median(mixed)} ms")
        assertTrue(median(counts) < QUEUE_LIMIT_MS, "counts took ${median(counts)} ms")
        assertTrue(median(answer.drop(1)) < ANSWER_LIMIT_MS, "answer took ${median(answer.drop(1))} ms")
        core.close()
    }
}
