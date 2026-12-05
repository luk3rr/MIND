/*
 * Filename: DeletedTextTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val DELETE = "UPDATE material SET deleted_at = '2026-03-04T00:00:00.000Z' WHERE title = 'Shared'"
private const val FORGET = "UPDATE chat_message SET deleted_at = '2026-03-04T00:00:00.000Z'"
private const val TEXTS = "SELECT text FROM chunk"
private const val CHATS = "SELECT question || answer || citations_json FROM chat_message"
private const val FOUND = "SELECT count(*) FROM chunk_fts WHERE chunk_fts MATCH 'Shared'"

/** The text of what was deleted goes once every device the workspace goes to has the deletion. */
class DeletedTextTest {
    private val root = Files.createTempDirectory("mind-deleted-text").toFile()
    private val base = Replica(root, "base").also { it.study("Shared") }
    private val pc = Replica(root, "pc", base.database)
    private val tablet = Replica(root, "tablet", base.database)
    private val phone = Replica(root, "phone", base.database)

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun Replica.emptyFor(vararg peers: Replica) {
        val logs = peers.map { peer -> peer.exchange { it.head().logId } }
        exchange { it.empty(logs) }
    }

    @Test
    fun aDeviceThatLagsHoldsTheText() {
        settle(pc, tablet, phone)
        pc.sql(DELETE, FORGET)
        tablet.pull(pc)
        pc.emptyFor(tablet, phone)
        assertEquals(listOf("About Shared."), pc.texts(TEXTS))

        phone.pull(pc)
        pc.emptyFor(tablet, phone)
        assertEquals(listOf(""), pc.texts(TEXTS))
        assertEquals(listOf("[]"), pc.texts(CHATS))
        assertEquals("0", pc.text(FOUND))
        pc.sql("INSERT INTO chunk_fts (chunk_fts) VALUES ('integrity-check')")
    }

    @Test
    fun emptyingIsNotAChangeAndEveryDeviceEndsTheSame() {
        settle(pc, tablet)
        pc.sql(DELETE, FORGET)
        tablet.pull(pc)
        val changes = pc.texts("SELECT entity || uid || seq || stamp FROM change ORDER BY seq")
        pc.emptyFor(tablet)
        assertEquals(changes, pc.texts("SELECT entity || uid || seq || stamp FROM change ORDER BY seq"))

        tablet.exchange { it.noteSeen(pc.exchange { p -> p.head().logId }, Long.MAX_VALUE) }
        tablet.emptyFor(pc)
        assertEquals(pc.content(), tablet.content())
    }

    @Test
    fun withNoOtherDeviceNothingIsEmptied() {
        pc.sql(DELETE)
        pc.exchange { it.empty(emptyList()) }
        assertEquals(listOf("About Shared."), pc.texts(TEXTS))
    }

    @Test
    fun whatIsNotDeletedKeepsItsText() {
        settle(pc, tablet)
        pc.sql("UPDATE material SET title = 'Renamed'")
        tablet.pull(pc)
        pc.emptyFor(tablet)
        assertEquals(listOf("About Shared."), pc.texts(TEXTS))
    }
}
