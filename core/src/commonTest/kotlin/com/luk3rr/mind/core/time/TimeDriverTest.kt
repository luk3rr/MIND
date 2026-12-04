/*
 * Filename: TimeDriverTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.time

import com.luk3rr.mind.core.TEST_NOW
import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.data
import com.luk3rr.mind.core.openCore
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class TimeDriverTest {
    @Test
    fun theTickerSavesTheOpenIntervalEveryFewSeconds() = runTest {
        var now = TEST_NOW
        val store = MemoryWorkspace()
        val core = openCore(store) { now }
        core.time.activity(TimeActivityInput(1, ActivitySource.CARDS))
        val ticker = launch { core.time.runTicker(1) }
        now += 40_000
        advanceTimeBy(TICK_MS + 1)
        runCurrent()
        assertEquals(40, store.intervals.single().seconds, "the first tick after the interval was 30 s old saved it")
        ticker.cancel()
    }

    @Test
    fun losingTheFocusPausesTheAutomaticCounting() = runTest {
        val store = MemoryWorkspace()
        val core = openCore(store)
        val lost = MutableSharedFlow<Unit>()
        val follower = launch {
            core.time.followFocus(
                1,
                object : AppFocus {
                    override val lost = lost
                },
            )
        }
        runCurrent()
        core.time.activity(TimeActivityInput(1, ActivitySource.CARDS))
        lost.emit(Unit)
        runCurrent()
        assertEquals(TimeStatus.PAUSED, core.time.state(WorkspaceOnlyInput(1)).data().status)
        follower.cancel()
    }
}
