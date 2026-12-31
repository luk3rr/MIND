/*
 * Filename: CollectionsTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.collections.CollectionsView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.data.exchange.RowExchange
import com.luk3rr.mind.data.exchange.WORKSPACE_RULES
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTime

private const val START = 1_773_154_800_000L
private const val WORKSPACES = 60
private const val COLLECTIONS = 200
private const val LINKS_PER_COLLECTION = 10

private fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data

private fun CollectionsView.names() = collections.map { it.name }

/** The collections over a real `collections.db`, in folders of their own that are removed after each test. */
@Suppress("TooManyFunctions") // one test per behaviour
class CollectionsTest {
    private val root = scratchFolder("mind-collections-core")
    private var now = START

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun core(dir: File) = MindCore.open(dir.absolutePath, { now }, { 0 })

    private suspend fun folder(name: String): Pair<File, CoreApi> {
        val dir = File(root, name)
        val core = core(dir)
        core.dataFolder.start().data()
        return dir to core
    }

    private fun CoreApi.close() = (this as AutoCloseable).close()

    private suspend fun CoreApi.workspace(name: String) = workspaces.create(WorkspaceCreateInput(name)).data().id

    @Test
    fun theDatabaseAppearsOnTheFirstCollectionAndNothingElseIsTouched() = runBlocking {
        val (dir, first) = folder("first")
        first.workspace("Matemática")
        assertFalse(first.collections.load().data().collections.isNotEmpty())
        assertFalse(File(dir, "collections.db").exists())
        first.close()
        val registry = File(dir, "app.db").readBytes()

        val core = core(dir)
        core.collections.create("Concurso A").data()
        core.close()

        assertTrue(File(dir, "collections.db").exists())
        assertFalse(File(dir, "collections.db.new").exists())
        assertFalse(File(dir, "planning.db").exists())
        assertContentEquals(registry, File(dir, "app.db").readBytes())
    }

    @Test
    fun workspacesGroupByCollectionAcrossSessionsAndOneMayBeInSeveral() = runBlocking {
        val (dir, first) = folder("groups")
        val math = first.workspace("Matemática")
        val law = first.workspace("Direito")
        val loose = first.workspace("Anotações")
        val a = first.collections.create("Concurso A").data().collections.single().uid
        val b = first.collections.create("Concurso B").data().collections.first { it.name == "Concurso B" }.uid
        first.collections.setMembership(math, setOf(a, b)).data()
        first.collections.setMembership(law, setOf(a)).data()
        first.close()

        val core = core(dir)
        val view = core.collections.load().data()

        assertEquals(listOf("Concurso A", "Concurso B"), view.names())
        assertEquals(listOf(listOf(law, math).sorted(), listOf(math)), view.collections.map { it.workspaceIds })
        assertEquals(listOf(loose), view.unassigned(listOf(math, law, loose)))
        assertEquals(listOf("Concurso A", "Concurso B"), view.of(math).map { it.name })
        core.close()
    }

    @Test
    fun deletingAWorkspaceTakesItOutOfTheCollectionsAndDeletingACollectionKeepsTheWorkspaces() = runBlocking {
        val (dir, core) = folder("deletes")
        val math = core.workspace("Matemática")
        val law = core.workspace("Direito")
        val a = core.collections.create("Concurso A").data().collections.single().uid
        core.collections.setMembership(math, setOf(a)).data()
        core.collections.setMembership(law, setOf(a)).data()

        core.workspaces.delete(WorkspaceDeleteInput(math)).data()
        val afterWorkspace = core.collections.load().data().collections.single()
        assertEquals(listOf(law), afterWorkspace.workspaceIds)
        assertEquals(0, afterWorkspace.absent)

        val afterCollection = core.collections.delete(a).data()
        assertEquals(emptyList(), afterCollection.collections)
        assertEquals(listOf("Direito"), core.listWorkspaces().data().workspaces.map { it.name })
        core.close()
        val counts = readOnlyDriver(File(dir, "collections.db").path).use { driver ->
            driver.rows("SELECT count(*), count(deleted_at) FROM collection_workspace") {
                with(Columns(it)) { listOf(int(), int()) }
            }.single()
        }
        assertEquals(listOf(2, 2), counts)
    }

    @Test
    fun takingAWorkspaceOutOfACollectionThatAbsorbedAnotherTakesEffect() = runBlocking {
        val (dir, core) = folder("joined")
        val math = core.workspace("Matemática")
        val kept = core.collections.create("Concurso A").data().collections.single().uid
        val joined = core.collections.create("Concurso B").data().collections.first { it.name == "Concurso B" }.uid
        core.collections.setMembership(math, setOf(joined)).data()
        // What a synchronization leaves when two devices made the same collection.
        writableDriver(File(dir, "collections.db").path).use {
            it.run(
                "UPDATE collection SET deleted_at = '2026-03-09T00:00:00.000Z', merged_into = '$kept' " +
                    "WHERE uid = '$joined'",
            )
        }
        assertEquals(listOf(math), core.collections.load().data().collection(kept)?.workspaceIds)

        val view = core.collections.setMembership(math, emptySet()).data()

        assertEquals(emptyList(), view.collection(kept)?.workspaceIds)
        core.close()
    }

    @Test
    fun thePlanningFiltersBySubjectsWhoseWorkspaceIsInTheCollection() = runBlocking {
        val (_, core) = folder("plan")
        val math = core.workspace("Matemática")
        val law = core.workspace("Direito")
        val a = core.collections.create("Concurso A").data().collections.single().uid
        core.collections.setMembership(math, setOf(a)).data()
        val subjects = listOf("Álgebra", "Constitucional", "Livre").map { name ->
            core.planning.createSubject(name).data().queue.first { it.title == name }.uid
        }
        core.planning.linkWorkspace(subjects[0], math).data()
        core.planning.linkWorkspace(subjects[1], law).data()

        val plan = core.planning.load().data()

        assertEquals(listOf(setOf(a), emptySet(), emptySet()), plan.queue.map { it.collectionUids })
        assertEquals(listOf("Concurso A"), plan.collections.map { it.name })
        core.collections.delete(a).data()
        assertEquals(emptyList(), core.planning.load().data().collections)
        core.close()
    }

    @Test
    fun aSnapshotOfAWorkspaceNeverHoldsTheCollections() = runBlocking {
        val (dir, core) = folder("snapshot")
        val id = core.workspace("Matemática")
        val a = core.collections.create("Concurso A").data().collections.single().uid
        core.collections.setMembership(id, setOf(a)).data()
        val folderName = File(dir, "workspaces").listFiles().orEmpty().single().name
        val store = FileSnapshotStore(dir.absolutePath, MindCore.known, { now })
        store.enable(folderName, "11111111-2222-4333-8444-555555555555")
        writableDriver(File(dir, "workspaces/$folderName/workspace.db").path).use {
            RowExchange(it, WORKSPACE_RULES, ChangeWriter(writerId(dir.absolutePath)) { now }).head()
        }
        val manifest = store.create(folderName, "Matemática")
        val bytes = java.io.ByteArrayOutputStream().also { out ->
            store.readSnapshot(
                manifest.snapshotId,
                object : com.luk3rr.mind.core.sync.ByteSink {
                    override fun write(bytes: ByteArray, offset: Int, length: Int) = out.write(bytes, offset, length)
                },
            )
        }.toByteArray()
        core.close()

        val copy = scratchFile("mind-snapshot-", ".db").also { it.writeBytes(bytes) }
        try {
            val tables = readOnlyDriver(copy.path).use { driver ->
                driver.rows("SELECT name FROM sqlite_master WHERE type = 'table'") { checkNotNull(Columns(it).text()) }
            }
            assertTrue("item" in tables)
            assertFalse("collection" in tables || "collection_workspace" in tables)
        } finally {
            copy.delete()
        }
    }

    @Test
    fun manyCollectionsAndWorkspacesAreListedFast() = runBlocking {
        val (dir, core) = folder("many")
        // Marking a workspace, even in no collection, gives it the identity the links are made from.
        repeat(WORKSPACES) { core.collections.setMembership(core.workspace("Workspace $it"), emptySet()).data() }
        core.close()
        val identities = identitiesOf(dir)
        assertEquals(WORKSPACES, identities.size)
        val at = "2026-12-06T10:00:00.000Z"
        val collections = (0 until COLLECTIONS).map { "c$it" }
        BundledStoreFactory { now }.openCollections(dir.absolutePath, writable = true).use { store ->
            store.write(now) {
                collections.forEach { insertCollection(it, "Coleção $it", at) }
                collections.forEachIndexed { index, uid ->
                    repeat(LINKS_PER_COLLECTION) { saveLink(uid, identities[(index + it) % WORKSPACES], true, at) }
                }
            }
        }
        val reopened = core(dir)
        var view = CollectionsView()
        val took = measureTime { view = reopened.collections.load().data() }
        reopened.close()

        assertEquals(COLLECTIONS, view.collections.size)
        assertTrue(view.collections.all { it.workspaceIds.size == LINKS_PER_COLLECTION })
        assertTrue(took < 1_000.milliseconds, "listing took $took")
    }

    private fun identitiesOf(dir: File): List<String> = File(dir, "workspaces").listFiles().orEmpty().map { folder ->
        readOnlyDriver(File(folder, "workspace.db").path).use { driver ->
            driver.rows("SELECT value FROM meta WHERE key = 'sync.workspace_id'") { checkNotNull(Columns(it).text()) }
        }.firstOrNull() ?: "none-${folder.name}"
    }
}
