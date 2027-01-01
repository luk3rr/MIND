/*
 * Filename: PageProgressTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.data.exchange.Replica
import com.luk3rr.mind.data.exchange.settle
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val DAY = "2026-03-10"

/** The pages read by day, over real databases: one row per device, which the others receive. */
class PageProgressTest {
    private val root = scratchFolder("mind-page-progress")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun material(replica: Replica) = replica.sql(
        "INSERT INTO material (title, kind, filename, stored_path, status, page_count, created_at) VALUES " +
            "('Book', 'pdf', 'a.pdf', 'files/a/a.pdf', 'indexed', 100, '2026-03-01T10:00:00.000Z')",
    )

    private fun read(replica: Replica, vararg pages: IntRange) = runBlocking {
        val driver = writableDriver(replica.database.path)
        SqlWritableWorkspaceStore(driver, writer = ChangeWriter(replica.device) { replica.now }).use { store ->
            pages.forEach { range -> store.write { addPages(1, DAY, range) } }
        }
    }

    private fun rows(replica: Replica) = runBlocking {
        SqlWritableWorkspaceStore(writableDriver(replica.database.path)).use { it.pageProgress() }
    }

    @Test
    fun theDayOfADeviceIsOneRowThatCountsAPageOnce() {
        val pc = Replica(root, "pc")
        material(pc)

        read(pc, 10..12, 11..14, 20..20)

        assertEquals(listOf("10-14,20"), rows(pc).map { it.ranges })
        assertEquals(listOf("page_progress"), pc.texts("SELECT entity FROM change WHERE entity = 'page_progress'"))
    }

    @Test
    fun theSameDayOnTwoDevicesArrivesAsTwoRowsOnBoth() {
        val pc = Replica(root, "pc")
        material(pc)
        val tablet = Replica(root, "tablet", File(pc.database.path))

        read(pc, 1..3)
        read(tablet, 3..5)
        settle(pc, tablet)

        assertEquals(listOf("1-3", "3-5"), rows(pc).map { it.ranges }.sorted())
        assertEquals(pc.content(), tablet.content())
    }

    @Test
    fun whatIsReadOfABookIsKeptWithTheCatalog() = runBlocking {
        val factory = BundledStoreFactory()
        factory.createAcervo(root.absolutePath, "2026-03-01T10:00:00.000Z")
        factory.openAcervo(root.absolutePath, writable = true).use { store ->
            store.write(1_000) {
                addPages("book-1", DAY, 1..2)
                addPages("book-1", DAY, 2..4)
            }
            assertEquals(listOf("1-4"), store.pageProgress().map { it.ranges })
        }
    }
}
