/*
 * Filename: DocumentTimeTest.kt
 * Created on: January 2, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.BookActivityInput
import com.luk3rr.mind.core.contract.DocumentTimeInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeStartInput
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.ingestion.MaterialFile
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// 2026-03-10 15:00 UTC; the study day turns at 4 in the morning, thirteen hours later.
private const val OPENED = 1_773_154_800_000L
private const val HALF_MINUTE = 30_000L
private const val HOUR = 3_600_000L
private const val FIRST = "book-1"
private const val SECOND = "book-2"

private fun <T> Result<T>.value(): T {
    if (this is Result.Fail) throw AssertionError(error.toString())
    return (this as Result.Ok<T>).data
}

/** The time of today spent on one document, over real databases and a clock the test moves. */
@Suppress("TooManyFunctions") // one test per behaviour, with the steps they share
class DocumentTimeTest {
    private val data = scratchFolder("mind-document-time")
    private var now = OPENED
    private val core: CoreApi = MindCore.open(data.absolutePath, { now }, { 0 })

    init {
        runBlocking { core.dataFolder.start().value() }
    }

    @AfterTest
    fun remove() {
        (core as AutoCloseable).close()
        data.deleteRecursively()
    }

    private suspend fun workspace(): Int {
        val id = core.workspaces.create(WorkspaceCreateInput("Teste")).value().id
        core.openWorkspace(id).value()
        return id
    }

    private suspend fun material(workspaceId: Int, name: String): Int {
        val file = MaterialFile("$name.md", "# $name\n\nA fictitious text about $name.".encodeToByteArray())
        return core.materials.importFiles(workspaceId, listOf(file)).value().materials.single().id
    }

    private suspend fun pass(minutes: Int) = repeat(minutes * 2) {
        now += HALF_MINUTE
        core.time.tick().value()
    }

    private suspend fun readMaterial(workspaceId: Int, materialId: Int, minutes: Int) {
        core.time.activity(TimeActivityInput(workspaceId, ActivitySource.READING, materialId = materialId)).value()
        pass(minutes)
    }

    private suspend fun ofMaterial(workspaceId: Int, materialId: Int) =
        core.time.documentSeconds(DocumentTimeInput(workspaceId, materialId = materialId)).value()

    private suspend fun ofBook(uid: String) = core.time.documentSeconds(DocumentTimeInput(bookUid = uid)).value()

    private suspend fun today(workspaceId: Int) =
        core.time.state(WorkspaceOnlyInput(workspaceId)).value().bySource.reading

    @Test
    fun eachMaterialKeepsItsOwnTimeAndBothMakeTheReadingOfTheDay() = runBlocking {
        val id = workspace()
        val cells = material(id, "cells")
        val rivers = material(id, "rivers")

        readMaterial(id, cells, 4)
        readMaterial(id, rivers, 2)
        assertEquals(240, ofMaterial(id, cells))
        assertEquals(120, ofMaterial(id, rivers))
        assertEquals(360, today(id))

        // Back to the first one: what it had is still there, and the open interval goes on top of it.
        readMaterial(id, cells, 1)
        assertEquals(300, ofMaterial(id, cells))
        assertEquals(120, ofMaterial(id, rivers))
        assertEquals(420, today(id))
    }

    @Test
    fun theTimeStandsStillPastTheIdleLimit() = runBlocking {
        val id = workspace()
        val cells = material(id, "cells")

        readMaterial(id, cells, 30)

        assertEquals(600, ofMaterial(id, cells))
        assertEquals(600, today(id))
    }

    @Test
    fun aNewStudyDayStartsFromNothing() = runBlocking {
        val id = workspace()
        val cells = material(id, "cells")
        readMaterial(id, cells, 5)
        core.time.blur().value()

        now = OPENED + 14 * HOUR

        assertEquals(0, ofMaterial(id, cells))
        assertEquals(0, today(id))
    }

    @Test
    fun booksCountApartWithOrWithoutAWorkspace() = runBlocking {
        core.time.bookActivity(BookActivityInput(FIRST)).value()
        pass(3)
        assertEquals(180, ofBook(FIRST))
        core.time.leaveBook(FIRST).value()
        core.time.bookActivity(BookActivityInput(SECOND)).value()
        pass(1)

        assertEquals(180, ofBook(FIRST))
        assertEquals(60, ofBook(SECOND))
        assertEquals(240, core.time.bookState()?.bySource?.reading)

        val id = workspace()
        val cells = material(id, "cells")
        readMaterial(id, cells, 2)
        assertEquals(60, ofBook(SECOND))
        assertEquals(120, ofMaterial(id, cells))
        assertEquals(360, today(id))
    }

    @Test
    fun theStopwatchStartedByHandTakesTheTimeForItself() = runBlocking {
        val id = workspace()
        val cells = material(id, "cells")
        core.time.start(TimeStartInput(id)).value()

        readMaterial(id, cells, 3)

        assertEquals(0, ofMaterial(id, cells))
        assertEquals(0, today(id))
    }
}
