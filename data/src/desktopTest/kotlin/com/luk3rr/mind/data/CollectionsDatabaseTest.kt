/*
 * Filename: CollectionsDatabaseTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.data.exchange.COLLECTIONS_RULES
import com.luk3rr.mind.data.exchange.Identity
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val AT = "2026-12-06T10:00:00.000Z"

/** `collections.db` made by its migration, in a folder of its own that is removed after each test. */
@Suppress("TooManyFunctions") // one test per behaviour
class CollectionsDatabaseTest {
    private val root = scratchFolder("mind-collections")
    private val factory = BundledStoreFactory()
    private val dir = root.absolutePath

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun texts(sql: String): List<String> = File(root, "collections.db").let { file ->
        readOnlyDriver(file.absolutePath).use { driver ->
            driver.rows(sql) { cursor ->
                with(Columns(cursor)) { List(columnCount(sql)) { text() ?: "∅" }.joinToString("|") }
            }
        }
    }

    private fun columnCount(sql: String) = sql.substringAfter("SELECT ").substringBefore(" FROM").split(',').size

    private suspend fun create() = factory.createCollections(dir, AT)

    @Test
    fun theDatabaseIsMadeByItsMigrationAndNothingElse() = runBlocking {
        assertFalse(factory.collectionsExists(dir))
        create()
        assertTrue(factory.collectionsExists(dir))
        assertEquals(
            listOf("0000_init.sql", "0001_sync_exchange.sql"),
            factory.openCollections(dir, writable = false).use {
                it.appliedMigrations()
            },
        )
        assertEquals(
            listOf(
                "change",
                "collection",
                "collection_workspace",
                "sqlite_sequence",
                "sync_discarded",
                "sync_log",
                "sync_peer",
                "writer",
            ).sorted(),
            texts("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE '%migrations' ORDER BY name"),
        )
        assertEquals(emptyList(), File(dir).list().orEmpty().filter { it.endsWith(".new") })
    }

    @Test
    fun migratingADatabaseThatIsUpToDateChangesNothing() = runBlocking {
        create()
        factory.migrateCollections(dir, "2027-01-01T00:00:00.000Z")
        assertEquals(
            listOf("0000_init.sql", "0001_sync_exchange.sql"),
            factory.openCollections(dir, writable = false).use {
                it.appliedMigrations()
            },
        )
    }

    @Test
    fun everyChangeIsNotedWithItsWriterAndOrder() = runBlocking {
        create()
        factory.openCollections(dir, writable = true).use { store ->
            store.write(NOW) {
                insertCollection("c1", "Concurso A", AT)
                saveLink("c1", "w1", present = true, at = AT)
            }
            store.write(NOW + 1) { renameCollection("c1", "Concurso B") }
        }
        val device = texts("SELECT device FROM writer").single()
        assertEquals(
            listOf("collection|c1|3|${NOW + 2}|$device", "collection_workspace|c1:w1|2|${NOW + 1}|$device"),
            texts("SELECT entity, uid, seq, stamp, device FROM change ORDER BY entity"),
        )
        assertEquals("3", texts("SELECT last_seq FROM writer").single())
    }

    @Test
    fun aWorkspaceTakenOutAndPutBackIsTheSameRowWithTheMarkCleared() = runBlocking {
        create()
        factory.openCollections(dir, writable = true).use { store ->
            store.write(NOW) {
                insertCollection("c1", "Concurso A", AT)
                saveLink("c1", "w1", present = true, at = AT)
            }
            store.write(NOW + 1) { saveLink("c1", "w1", present = false, at = "2026-12-06T11:00:00.000Z") }
            assertTrue(store.rows().links.single().deleted)
            store.write(NOW + 2) { saveLink("c1", "w1", present = true, at = "2026-12-06T12:00:00.000Z") }
            assertFalse(store.rows().links.single().deleted)
        }
        assertEquals("1", texts("SELECT count(*) FROM collection_workspace").single())
    }

    @Test
    fun rowsAreMarkedAsDeletedNeverRemoved() = runBlocking {
        create()
        factory.openCollections(dir, writable = true).use { store ->
            store.write(NOW) {
                insertCollection("c1", "Concurso A", AT)
                saveLink("c1", "w1", present = true, at = AT)
            }
            store.write(NOW + 1) { deleteCollection("c1", AT) }
            assertTrue(store.rows().collections.single().deleted)
        }
        val driver = writableDriver(File(root, "collections.db").absolutePath)
        driver.use {
            assertFails { it.run("DELETE FROM collection WHERE uid = 'c1'") }
            assertFails { it.run("DELETE FROM collection_workspace") }
        }
        assertEquals("1", texts("SELECT count(*) FROM collection").single())
    }

    @Test
    fun aTransactionThatFailsKeepsNothing() = runBlocking {
        create()
        factory.openCollections(dir, writable = true).use { store ->
            assertFails {
                store.write(NOW) {
                    insertCollection("c1", "Concurso A", AT)
                    error("interrupted")
                }
            }
            assertEquals(emptyList(), store.rows().collections)
        }
        assertEquals("0", texts("SELECT count(*) FROM change").single())
    }

    @Test
    fun aReadOnlyStoreRefusesToWrite() = runBlocking {
        create()
        factory.openCollections(dir, writable = false).use { store ->
            assertFails { store.write(NOW) { insertCollection("c1", "Concurso A", AT) } }
        }
        Unit
    }

    @Test
    fun everyColumnOfTheTablesIsClassifiedForTheSynchronization() {
        runBlocking { create() }
        assertEquals(
            texts("SELECT DISTINCT tbl_name FROM sqlite_master WHERE sql LIKE '%INSERT INTO change%'").sorted(),
            COLLECTIONS_RULES.map { it.table }.sorted(),
        )
        COLLECTIONS_RULES.forEach { rules ->
            val identity = (rules.identity as Identity.Own).column
            val known = rules.columns.map { it.name } + rules.local + identity
            assertEquals(
                texts("SELECT name FROM pragma_table_info('${rules.table}') ORDER BY name"),
                known.sorted(),
                rules.table,
            )
        }
    }
}
