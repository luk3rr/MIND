/*
 * Filename: SpikeAsserts.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import kotlin.test.assertEquals

internal fun assertConverged(one: Replica, two: Replica, where: String = "") {
    assertSame(one.db.contents(), two.db.contents(), where)
    assertSame(one.db.counters(), two.db.counters(), "$where counters")
    listOf(one, two).forEach {
        assertEquals(emptyList(), it.db.rows("PRAGMA foreign_key_check"))
        // Fails when the search index no longer matches the text of the chunks.
        it.db.run("INSERT INTO chunk_fts (chunk_fts, rank) VALUES ('integrity-check', 1)")
    }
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

/** Compares row by row, so a failure shows only what differs. */
internal fun <K> assertSame(one: Map<K, Any?>, two: Map<K, Any?>, where: String) {
    val different = (one.keys + two.keys).filter { one[it] != two[it] }.map { "$it: ${one[it]} != ${two[it]}" }
    assertEquals(emptyList(), different, where)
}
