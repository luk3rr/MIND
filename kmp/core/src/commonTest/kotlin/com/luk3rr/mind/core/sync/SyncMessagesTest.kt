/*
 * Filename: SyncMessagesTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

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
            vector = VersionVector(mapOf("a" to 2L)),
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
    fun `the vector is a plain JSON object`() {
        val text = SyncJson.encodeToString(VersionVector.serializer(), VersionVector(mapOf("a" to 1L, "b" to 2L)))
        assertEquals("{\"a\":1,\"b\":2}", text)
    }

    @Test
    fun `errors keep their code names on the wire`() {
        val text = SyncJson.encodeToString(SyncError.serializer(), SyncError(SyncErrorCode.SYNC_OFF, "off"))
        assertEquals("{\"code\":\"SYNC_OFF\",\"message\":\"off\"}", text)
    }

    @Test
    fun `zero counters do not change what a vector means`() {
        val withZero = VersionVector(mapOf("a" to 2L, "b" to 0L))
        assertEquals(SyncDecision.EQUAL, withZero.compareTo(VersionVector(mapOf("a" to 2L))))
        assertEquals(VersionVector(mapOf("a" to 2L)), withZero.normalized())
    }
}
