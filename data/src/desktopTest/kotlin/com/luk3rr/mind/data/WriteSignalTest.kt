/*
 * Filename: WriteSignalTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.sync.WriteSignal
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

private const val START = 1_773_154_800_000L

private fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data

/** The stores say what they committed, so the synchronization can tell the other devices. */
class WriteSignalTest {
    private val root = scratchFolder("mind-write-signal")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun CoreApi.close() = (this as AutoCloseable).close()

    @Test
    fun aCommittedWriteInEachDatabaseIsTold() = runBlocking {
        val core = MindCore.open(File(root, "folder").absolutePath, { START }, { 0 })
        core.dataFolder.start().data()
        val seen = mutableListOf<WriteSignal>()
        val listening = launch(start = CoroutineStart.UNDISPATCHED) {
            (core as DefaultCoreApi).syncWrites.collect { seen += it }
        }

        core.workspaces.create(WorkspaceCreateInput("Study")).data()
        core.planning.createSubject("Algebra").data()
        core.collections.create("Group").data()
        yield()
        listening.cancelAndJoin()
        core.close()

        assertEquals(WriteSignal.Planning, seen.single { it == WriteSignal.Planning })
        assertEquals(WriteSignal.Collections, seen.single { it == WriteSignal.Collections })
    }

    @Test
    fun aWriteThatFailsAndRollsBackIsNotTold() = runBlocking {
        val dir = copySampleDataDir().also { File(it, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n") }
        val factory = BundledStoreFactory()
        val store = factory.openWritableWorkspace(dir.absolutePath, "sample")
        val seen = mutableListOf<WriteSignal>()
        val listening: Job = launch(start = CoroutineStart.UNDISPATCHED) { factory.writes.collect { seen += it } }

        assertFailsWith<IllegalStateException> {
            store.write { error("stop in the middle") }
        }
        store.write { }
        yield()
        listening.cancelAndJoin()
        store.close()

        assertEquals(listOf<WriteSignal>(WriteSignal.Workspace("sample")), seen)
    }
}
