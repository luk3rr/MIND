/*
 * Filename: WritableStoreTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.fsrs.FsrsScheduler
import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.FOLDER_NOT_CLAIMED
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.ReviewLogRow
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.study.Rating
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SAMPLE_NOW = 1_773_154_800_000L
private const val THREADS = 4
private const val WRITES_PER_THREAD = 25
private const val BUSY_ITEM = 4

private val KNOWN =
    KnownMigrations(
        app = GeneratedMigrations.app.map { it.id },
        workspace = GeneratedMigrations.workspace.map { it.id },
    )

private fun core(dir: File) = DefaultCoreApi(BundledStoreFactory(), dir.absolutePath, KNOWN) { SAMPLE_NOW }

private fun workspaceFile(dir: File) = File(dir, "workspaces/sample/workspace.db")

private fun claim(dir: File) = File(dir, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")

private fun reviewLogRows(store: WritableWorkspaceStore): List<ReviewLogRow> =
    (store as SqlWritableWorkspaceStore).database.reviewLogQueries
        .selectAll { _, itemId, rating, reviewedAt, previous, duration, day ->
            ReviewLogRow(itemId.toInt(), rating.toInt(), reviewedAt, previous, duration, day)
        }.executeAsList()

private fun scheduleOf(itemId: Int): CardScheduleRow {
    val schedule = FsrsScheduler().review(null, Rating.GOOD, SAMPLE_NOW)
    return CardScheduleRow(itemId, schedule.fsrsJson, schedule.due, schedule.state, schedule.reps, schedule.lapses)
}

class WritableStoreTest {
    private fun open(dir: File): WritableWorkspaceStore = runBlocking {
        BundledStoreFactory().openWritableWorkspace(dir.absolutePath, "sample")
    }

    @Test
    fun aFolderWithoutTheMarkerStaysReadOnlyAndNothingChangesOnDisk() = runBlocking {
        val dir = copySampleDataDir()
        val databases = {
            dir.walkTopDown().filter { it.isFile && it.name.endsWith(".db") }.associate {
                it.relativeTo(dir).path to
                    sha256(it)
            }
        }
        val before = databases()
        val core = core(dir)
        val session = assertIs<Result.Ok<*>>(core.openWorkspace(1))
        assertEquals(listOf(FOLDER_NOT_CLAIMED), session.warnings)
        val refused = core.writing(1) { store ->
            store.write { saveCardState(scheduleOf(3), "t") }
            Result.Ok(Unit)
        }
        assertEquals(ErrorCode.VALIDATION_ERROR, assertIs<Result.Fail>(refused).error.code)
        core.close()
        assertEquals(before, databases(), "no database file changed")
        // Opening a WAL database leaves empty -wal and -shm files beside it; a write would leave a non-empty one.
        assertTrue(dir.walkTopDown().filter { it.name.endsWith("-wal") }.all { it.length() == 0L })
        assertNull(File(dir, FOLDER_MARKER_FILE).takeIf { it.exists() })
    }

    @Test
    fun claimingMarksTheFolderAndTheWorkspaceReopensForWriting() = runBlocking {
        val dir = copySampleDataDir()
        val core = core(dir)
        core.openWorkspace(1)
        val claimed = assertIs<Result.Ok<*>>(core.claimDataFolder(1))
        assertTrue(claimed.warnings.isEmpty())
        assertEquals("mind-kmp-data v1", File(dir, FOLDER_MARKER_FILE).readText().trim())
        val written = core.writing(1) { store ->
            store.write { saveCardState(scheduleOf(3), "2026-03-10T15:00:00.000Z") }
            Result.Ok(store.cardState(3))
        }
        assertEquals(3, assertIs<Result.Ok<CardScheduleRow?>>(written).data?.itemId)
        core.close()
    }

    @Test
    fun aWriteIsKeptAndAFailureInTheMiddleLeavesNothing() = runBlocking {
        val dir = copySampleDataDir().also(::claim)
        val store = open(dir)
        store.write {
            saveCardState(scheduleOf(3), "2026-03-10T15:00:00.000Z")
            addReview(ReviewLogRow(3, 3, "2026-03-10T15:00:00.000Z", null, 4_200L, "2026-03-10"))
        }
        assertEquals(3, store.cardState(3)?.itemId)
        assertEquals(1, reviewLogRows(store).size)

        assertFailsWith<IllegalStateException> {
            store.write {
                saveCardState(scheduleOf(BUSY_ITEM), "2026-03-10T16:00:00.000Z")
                addReview(ReviewLogRow(BUSY_ITEM, 1, "2026-03-10T16:00:00.000Z", null, null, "2026-03-10"))
                error("disk full")
            }
        }
        assertEquals(1, store.cardState(BUSY_ITEM)?.reps, "the card keeps the state it had")
        assertEquals(1, reviewLogRows(store).size, "the failed review left no line")
        store.close()
    }

    @Test
    fun foreignKeysAreOnSoALineForAMissingItemIsRefused() = runBlocking {
        val dir = copySampleDataDir().also(::claim)
        val store = open(dir)
        assertFailsWith<Exception> {
            store.write { addReview(ReviewLogRow(9_999, 3, "2026-03-10T15:00:00.000Z", null, null, "2026-03-10")) }
        }
        assertTrue(reviewLogRows(store).isEmpty())
        store.close()
    }

    @Test
    fun theJournalIsWalLikeInTheElectronApp() = runBlocking {
        val dir = copySampleDataDir().also(::claim)
        open(dir).close()
        val connection = BundledSQLiteDriver().open(workspaceFile(dir).absolutePath)
        val mode = connection.prepare("PRAGMA journal_mode").use {
            it.step()
            it.getText(0)
        }
        connection.close()
        assertEquals("wal", mode)
    }

    @Test
    fun writesFromSeveralCoroutinesDoNotInterleave() = runBlocking {
        val dir = copySampleDataDir().also(::claim)
        val store = open(dir)
        (1..THREADS).map { worker ->
            async(Dispatchers.Default) {
                repeat(WRITES_PER_THREAD) { n ->
                    store.write {
                        addReview(ReviewLogRow(3, 3, "2026-03-10T15:00:0$worker.$n", null, null, "2026-03-10"))
                    }
                }
            }
        }.awaitAll()
        assertEquals(THREADS * WRITES_PER_THREAD, reviewLogRows(store).size)
        store.close()
    }

    @Test
    fun theOriginalSampleIsNeverTheOneWritten() {
        val first = copySampleDataDir().also(::claim)
        val second = copySampleDataDir()
        val untouched = sha256(workspaceFile(second))
        open(first).also { store ->
            runBlocking {
                store.write { addReview(ReviewLogRow(3, 3, "2026-03-10T15:00:00.000Z", null, null, "2026-03-10")) }
            }
        }.close()
        assertEquals(untouched, sha256(workspaceFile(second)))
        assertNull(File(second, FOLDER_MARKER_FILE).takeIf { it.exists() })
    }

    /**
     * Leaves a copy written by the app in `build/reopen`, with what was written, for the TypeScript core to open
     * (`scripts/parity/reopen.ts`): the proof that the file the app writes opens in the Electron app.
     */
    @Test
    fun aCopyWrittenByTheAppIsLeftForTheElectronCoreToOpen() = runBlocking {
        val target =
            File(checkNotNull(System.getProperty("mind.reopenDir")) { "mind.reopenDir is not set" }, "rate-one-card")
        target.deleteRecursively()
        val dir = copySampleDataDir()
        claim(dir)
        val schedule = FsrsScheduler().review(null, Rating.GOOD, SAMPLE_NOW)
        val row = CardScheduleRow(3, schedule.fsrsJson, schedule.due, schedule.state, schedule.reps, schedule.lapses)
        val core = core(dir)
        core.openWorkspace(1)
        core.writing(1) { store ->
            store.write {
                saveCardState(row, "2026-03-10T15:00:00.000Z")
                addReview(ReviewLogRow(3, 3, "2026-03-10T15:00:00.000Z", null, 4_200L, "2026-03-10"))
            }
            Result.Ok(Unit)
        }
        core.close()
        dir.copyRecursively(target)
        File(target, "expected.json").writeText(
            buildJsonObject {
                put("workspaceFolder", "sample")
                put(
                    "cardState",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("itemId", row.itemId)
                                put("fsrsJson", row.fsrsJson)
                                put("due", row.due)
                                put("state", row.state)
                                put("reps", row.reps)
                                put("lapses", row.lapses)
                            },
                        )
                    },
                )
                put(
                    "reviewLog",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("itemId", 3)
                                put("rating", 3)
                                put("reviewedAt", "2026-03-10T15:00:00.000Z")
                                put("durationMs", 4_200)
                                put("day", "2026-03-10")
                            },
                        )
                    },
                )
            }.toString(),
        )
        assertTrue(File(target, "expected.json").isFile)
    }
}
