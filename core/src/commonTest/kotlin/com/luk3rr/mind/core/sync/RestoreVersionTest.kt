/*
 * Filename: RestoreVersionTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RestoreVersionTest {
    private fun lost(replacedAtMs: Long, text: String) = LostRow(
        RowChange("item", "old", 5, "b", JsonObject(mapOf("text" to JsonPrimitive(text)))),
        replacedAtMs,
        null,
    )

    private fun version(replacedAtMs: Long) =
        LostVersion("k", SYNC_ID, "item", "old", "Study", HistoryKind.CARD, "old", "B", 5, replacedAtMs, emptyList())

    @Test
    fun `a restored version is written here, announced, and reaches the other device`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.logA().lostRows += lost(9, "old text")
        val seen = mutableListOf<DataChanged>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            pairing.a.engine.dataChanged.collect { seen += it }
        }

        val done = pairing.a.engine.restoreVersion(pairing.wa.id, version(9))
        runCurrent()

        assertEquals(Restoration.Done, done)
        assertEquals("old text", pairing.logA().content()["old"])
        assertEquals(setOf("item"), seen.single().entities)
        pairing.b.engine.syncNow()
        assertEquals("old text", pairing.logB().content()["old"])
        assertTrue(pairing.logA().lostRows.isEmpty())
    }

    @Test
    fun `a version that is not in the list any more is refused and nothing is announced`() = runTest {
        val pairing = Pairing(this).paired()
        val seen = mutableListOf<DataChanged>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            pairing.a.engine.dataChanged.collect { seen += it }
        }

        val refused = pairing.a.engine.restoreVersion(pairing.wa.id, version(9))
        runCurrent()

        assertEquals(Restoration.Refused(RestoreRefusal.GONE), refused)
        assertTrue(seen.isEmpty())
    }
}
