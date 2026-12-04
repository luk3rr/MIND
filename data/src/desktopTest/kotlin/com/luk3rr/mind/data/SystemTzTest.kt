/*
 * Filename: SystemTzTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** 2026-03-10T15:00:00.000Z. */
private const val INSTANT = 1_773_154_800_000L

class SystemTzTest {
    private fun withZone(id: String, check: () -> Unit) {
        val saved = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone(id))
            check()
        } finally {
            TimeZone.setDefault(saved)
        }
    }

    @Test
    fun theOffsetIsTheMinutesTheLocalClockIsBehindUtc() {
        withZone("America/Sao_Paulo") { assertEquals(180, systemTzOffset(INSTANT)) }
        withZone("Asia/Singapore") { assertEquals(-480, systemTzOffset(INSTANT)) }
        withZone("UTC") { assertEquals(0, systemTzOffset(INSTANT)) }
    }

    @Test
    fun theOffsetFollowsDaylightSavingTime() {
        withZone("America/New_York") {
            assertEquals(300, systemTzOffset(1_767_225_600_000L), "winter, 2026-01-01")
            assertEquals(240, systemTzOffset(1_782_864_000_000L), "summer, 2026-07-01")
        }
    }
}
