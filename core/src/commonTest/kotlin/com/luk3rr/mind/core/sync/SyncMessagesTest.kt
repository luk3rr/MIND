/*
 * Filename: SyncMessagesTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class SyncMessagesTest {
    @Test
    fun `a manifest survives the wire and ignores fields it does not know`() {
        val manifest = SnapshotManifest(
            snapshotId = "snap-1",
            syncId = "sync-1",
            name = "Concursos",
            schemaRevision = "0008_item_images",
            writer = "a",
            dbSize = 10,
            dbSha256 = "0".repeat(64),
            files = listOf(ManifestFile("ab", "png", 3)),
        )
        val text = SyncJson.encodeToString(SnapshotManifest.serializer(), manifest)
        assertEquals(manifest, SyncJson.decodeFromString(SnapshotManifest.serializer(), text))
        val extended = text.dropLast(1) + ",\"future\":true}"
        assertEquals(manifest, SyncJson.decodeFromString(SnapshotManifest.serializer(), extended))
    }

    @Test
    fun `a batch of changes survives the wire`() {
        val change = RowChange("topic", "u1", 7, "a", JsonObject(mapOf("name" to JsonPrimitive("Law"))))
        val batch = ChangeBatch("log", 3, 9, listOf(change))
        val text = SyncJson.encodeToString(ChangeBatch.serializer(), batch)
        assertEquals(batch, SyncJson.decodeFromString(ChangeBatch.serializer(), text))
    }

    @Test
    fun `a peer of the first protocol is still understood well enough to be refused`() {
        val hello = SyncJson.decodeFromString(
            Hello.serializer(),
            "{\"protocol\":1,\"deviceId\":\"a\",\"name\":\"A\",\"appVersion\":\"0\"}",
        )
        assertEquals(1, hello.protocol)
    }

    @Test
    fun `errors keep their code names on the wire`() {
        val text = SyncJson.encodeToString(SyncError.serializer(), SyncError(SyncErrorCode.SYNC_OFF, "off"))
        assertEquals("{\"code\":\"SYNC_OFF\",\"message\":\"off\"}", text)
    }
}
