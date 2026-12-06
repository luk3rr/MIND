/*
 * Filename: LostVersionsTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

private fun row(entity: String, uid: String, device: String, vararg values: Pair<String, String?>) = RowChange(
    entity,
    uid,
    1_000,
    device,
    JsonObject(values.associate { (name, text) -> name to JsonPrimitive(text) }),
)

private fun listed(vararg rows: LostRow) =
    lostVersionsOf(rows.toList(), "sync-1", "Biologia", "me") { if (it == "peer") "Notebook" else "outro aparelho" }

class LostVersionsTest {
    @Test
    fun `a version is listed with its kind, its name, who wrote it and what is different now`() {
        val lost = row("topic", "t1", "peer", "name" to "Genética", "deleted_at" to null)
        val now = row("topic", "t1", "me", "name" to "Genetica", "deleted_at" to null)
        val shown = listed(LostRow(lost, 5_000, now)).single()
        assertEquals(HistoryKind.TOPIC to "Genética", shown.kind to shown.name)
        assertEquals("Notebook", shown.deviceName)
        assertEquals(listOf("name"), shown.changed)
        assertEquals(5_000L, shown.replacedAtMs)
    }

    @Test
    fun `what the app cannot bring back safely is not listed`() {
        val review = row("review_log", "r1", "peer", "rating" to "3")
        val topic = row("topic", "t1", "me", "name" to "Genética")
        val shown = listed(LostRow(review, 1, null), LostRow(topic, 2, null))
        assertEquals(listOf("Genética"), shown.map { it.name })
        assertEquals("este aparelho", shown.single().deviceName)
        assertEquals(emptyList(), shown.single().changed.filter { it == "never" })
    }

    @Test
    fun `a bookkeeping column is not a change`() {
        val lost = row("topic", "t1", "peer", "name" to "Genética", "deleted_at" to null)
        val now = row("topic", "t1", "me", "name" to "Genética", "deleted_at" to "2026-01-01")
        assertEquals(emptyList(), listed(LostRow(lost, 1, now)).single().changed)
    }
}
