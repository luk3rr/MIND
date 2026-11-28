/*
 * Filename: WriterLockTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WriterLockTest {
    @Test
    fun readsAValidLock() {
        val lock =
            WriterLock.parse("""{"app":"kmp","pid":7,"startedAt":"2026-01-01T00:00:00.000Z","version":"1.0.0"}""")
        assertEquals(WriterLock("kmp", 7, "2026-01-01T00:00:00.000Z", "1.0.0"), lock)
    }

    @Test
    fun theVersionIsOptionalAndUnknownFieldsAreIgnored() {
        val lock = WriterLock.parse("""{"app":"electron","pid":1,"startedAt":"x","extra":true}""")
        assertEquals("", lock?.version)
    }

    @Test
    fun aLockThatIsNotValidIsNull() {
        assertNull(WriterLock.parse(""))
        assertNull(WriterLock.parse("not json"))
        assertNull(WriterLock.parse("""{"app":"electron"}"""))
        assertNull(WriterLock.parse("""{"app":"electron","pid":"one","startedAt":"x"}"""))
    }

    @Test
    fun theNamesAreTheOnesOfTheContract() {
        assertEquals(".mind-writer.lock", WRITER_LOCK_FILE)
        assertEquals("WRITER_ACTIVE", WRITER_ACTIVE)
    }
}
