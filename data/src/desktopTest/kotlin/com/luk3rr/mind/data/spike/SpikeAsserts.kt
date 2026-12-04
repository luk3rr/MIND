/*
 * Filename: SpikeAsserts.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import kotlin.test.assertEquals

internal fun assertConverged(one: Replica, two: Replica) {
    assertEquals(one.db.contents(), two.db.contents())
    assertEquals(one.db.counters(), two.db.counters())
    listOf(one, two).forEach { assertEquals(emptyList(), it.db.rows("PRAGMA foreign_key_check")) }
}

/** Runs the same conflict with either device taking the changes of the other first. */
internal fun eitherFirst(arrange: (Replica, Replica) -> Unit, check: (Replica, Replica) -> Unit) {
    for (swapped in listOf(false, true)) {
        twoDevices { pc, tablet ->
            arrange(pc, tablet)
            if (swapped) settle(tablet, pc) else settle(pc, tablet)
            assertConverged(pc, tablet)
            check(pc, tablet)
        }
    }
}
