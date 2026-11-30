/*
 * Filename: SwapWaitTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.openCore
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SwapWaitTest {
    @Test
    fun `opening a workspace waits while synchronization swaps its database`() = runTest {
        val core = openCore(MemoryWorkspace())
        val catalog = core.syncCatalog
        val workspace = catalog.list().first()
        val inside = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val swap = launch { catalog.closed(workspace) { inside.complete(Unit).also { release.await() } } }
        runCurrent()
        assertTrue(inside.isCompleted)

        val opening = async { core.openWorkspace(workspace.id) }
        runCurrent()
        assertFalse(opening.isCompleted)

        release.complete(Unit)
        swap.join()
        assertIs<Result.Ok<*>>(opening.await())
    }

    @Test
    fun `a workspace that was open is open again after the swap`() = runTest {
        val core = openCore(MemoryWorkspace())
        val catalog = core.syncCatalog
        val workspace = catalog.list().first()
        catalog.closed(workspace) { }
        assertIs<Result.Ok<*>>(core.listItems(workspace.id))
    }
}
