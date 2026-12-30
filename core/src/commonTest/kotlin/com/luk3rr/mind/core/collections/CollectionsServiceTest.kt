/*
 * Filename: collections/CollectionsServiceTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.NoCollections
import com.luk3rr.mind.core.TEST_NOW
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.data
import com.luk3rr.mind.core.planning.PLANNING_MIGRATION
import com.luk3rr.mind.core.planning.PlanFilter
import com.luk3rr.mind.core.planning.within
import com.luk3rr.mind.core.store.KnownMigrations
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class Collections {
    val files = MemoryCollections()
    private var next = 0

    val core = DefaultCoreApi(
        files,
        "/data",
        KnownMigrations(listOf("a0"), emptyList(), listOf(PLANNING_MIGRATION), listOf(COLLECTIONS_MIGRATION)),
        ids = IdSource { "id-${next++}" },
    ) { TEST_NOW }
    val api = core.collections

    /** The identity the in-memory workspace 1 is given. */
    fun identity() = files.planning.memory.workspace.settings["sync.workspace_id"]
}

private fun failure(result: Result<*>) = assertIs<Result.Fail>(result).error

private fun CollectionsView.names() = collections.map { it.name }

class CollectionsServiceTest {
    @Test
    fun lookingAtCollectionsThatDoNotExistMakesNoDatabase() = runTest {
        val collections = Collections()

        val view = collections.api.load().data()

        assertEquals(CollectionsView(emptyList(), writable = true), view)
        assertNull(collections.files.rows)
        assertEquals(0, collections.files.openStores)
    }

    @Test
    fun collectionsAreMadeWithATrimmedNameAndListedInAlphabeticalOrder() = runTest {
        val collections = Collections()

        collections.api.create("  Concurso B ").data()
        collections.api.create("avaliação").data()
        val view = collections.api.create("Concurso A").data()

        assertEquals(listOf("avaliação", "Concurso A", "Concurso B"), view.names())
        assertTrue(view.collections.all { it.workspaceIds.isEmpty() && it.absent == 0 })
    }

    @Test
    fun aNameNeedsToBeShortAndNotTakenWithoutRegardToCase() = runTest {
        val collections = Collections()
        collections.api.create("Concurso A").data()

        assertEquals(ErrorCode.VALIDATION_ERROR, failure(collections.api.create("   ")).code)
        assertEquals("name", failure(collections.api.create("x".repeat(81))).fields?.single()?.field)
        assertEquals("Já existe uma coleção com esse nome.", failure(collections.api.create("CONCURSO a")).message)
        collections.api.create("x".repeat(80)).data()
        assertEquals(2, collections.files.rows?.collections?.size)
    }

    @Test
    fun renamingKeepsTheRulesAndAllowsChangingOnlyTheCase() = runTest {
        val collections = Collections()
        val view = collections.api.create("Concurso A").data()
        collections.api.create("Concurso B").data()
        val uid = view.collections.single().uid

        assertEquals("Já existe uma coleção com esse nome.", failure(collections.api.rename(uid, "concurso b")).message)
        assertEquals(listOf("concurso a", "Concurso B"), collections.api.rename(uid, "concurso a").data().names())
        assertEquals(ErrorCode.VALIDATION_ERROR, failure(collections.api.rename("nope", "Outra")).code)
    }

    @Test
    fun aWorkspaceIsInSeveralCollectionsAndGetsItsIdentityOnlyWhenMarked() = runTest {
        val collections = Collections()
        val first = collections.api.create("Concurso A").data().collections.single().uid
        val second = collections.api.create("Concurso B").data().collections.first { it.name == "Concurso B" }.uid
        assertNull(collections.identity())

        val view = collections.api.setMembership(1, setOf(first, second)).data()

        assertEquals(listOf(listOf(1), listOf(1)), view.collections.map { it.workspaceIds })
        assertEquals(2, view.of(1).size)
        assertEquals(
            setOf(checkNotNull(collections.identity())),
            checkNotNull(collections.files.rows).links.map { it.workspaceUid }.toSet(),
        )
        val afterwards = collections.api.setMembership(1, setOf(second)).data()
        assertEquals(listOf(emptyList(), listOf(1)), afterwards.collections.map { it.workspaceIds })
        assertEquals(listOf("Concurso B"), afterwards.of(1).map { it.name })
        assertEquals(listOf(1), collections.api.setMembership(1, emptySet()).data().unassigned(listOf(1)))
    }

    @Test
    fun aCollectionDeletedBeforeSavingStopsTheWholeChange() = runTest {
        val collections = Collections()
        val uid = collections.api.create("Concurso A").data().collections.single().uid
        collections.api.delete(uid).data()

        val refused = failure(collections.api.setMembership(1, setOf(uid)))

        assertEquals(ErrorCode.VALIDATION_ERROR, refused.code)
        assertEquals(emptyList(), checkNotNull(collections.files.rows).links)
    }

    @Test
    fun creatingAndMarkingIsOneWriteAndKeepsTheOtherCollections() = runTest {
        val collections = Collections()
        val first = collections.api.create("Concurso A").data().collections.single().uid
        collections.api.setMembership(1, setOf(first)).data()

        val view = collections.api.createAndAssign(1, "Concurso B").data()

        assertEquals(listOf(listOf(1), listOf(1)), view.collections.map { it.workspaceIds })
        assertEquals(ErrorCode.VALIDATION_ERROR, failure(collections.api.createAndAssign(1, "concurso b")).code)
        assertEquals(2, checkNotNull(collections.files.rows).collections.size)
    }

    @Test
    fun deletingACollectionTakesTheWorkspacesOutAndLeavesTheOthersAlone() = runTest {
        val collections = Collections()
        val first = collections.api.create("Concurso A").data().collections.single().uid
        val second = collections.api.create("Concurso B").data().collections.first { it.name == "Concurso B" }.uid
        collections.api.setMembership(1, setOf(first, second)).data()

        val view = collections.api.delete(first).data()

        assertEquals(listOf("Concurso B"), view.names())
        assertEquals(listOf(1), view.collections.single().workspaceIds)
        assertTrue(checkNotNull(collections.files.rows).links.single { it.collectionUid == first }.deleted)
    }

    @Test
    fun aLinkToAWorkspaceThatIsNotOnThisDeviceIsKeptAndCountedAsAbsent() = runTest {
        val collections = Collections()
        val uid = collections.api.create("Concurso A").data().collections.single().uid
        collections.api.setMembership(1, setOf(uid)).data()
        collections.files.rows = checkNotNull(collections.files.rows).let { rows ->
            rows.copy(links = rows.links + com.luk3rr.mind.core.store.CollectionLinkRow(uid, "elsewhere", false))
        }

        val view = collections.api.load().data().collections.single()

        assertEquals(listOf(1), view.workspaceIds)
        assertEquals(1, view.absent)
    }

    @Test
    fun deletingAWorkspaceTakesItOutOfEveryCollection() = runTest {
        val collections = Collections()
        val uid = collections.api.create("Concurso A").data().collections.single().uid
        collections.api.setMembership(1, setOf(uid)).data()

        collections.core.workspaces.delete(com.luk3rr.mind.core.contract.WorkspaceDeleteInput(1)).data()

        assertTrue(checkNotNull(collections.files.rows).links.single().deleted)
        assertEquals(0, collections.api.load().data().collections.single().absent)
    }

    @Test
    fun nothingChangesWhileAnotherAppHoldsTheFolder() = runTest {
        val collections = Collections()
        collections.api.create("Concurso A").data()
        collections.files.planning.memory.marker = null

        val refused = failure(collections.api.create("Concurso B"))

        assertEquals(ErrorCode.VALIDATION_ERROR, refused.code)
        assertEquals(false, collections.api.load().data().writable)
        assertEquals(1, checkNotNull(collections.files.rows).collections.size)
    }

    @Test
    fun aFailedWriteKeepsNothingAndANewerDatabaseIsRefused() = runTest {
        val collections = Collections()
        collections.api.create("Concurso A").data()
        collections.files.failWrites = true
        assertEquals(ErrorCode.OPEN_FAILED, failure(collections.api.create("Concurso B")).code)
        collections.files.failWrites = false
        assertEquals(1, checkNotNull(collections.files.rows).collections.size)

        collections.files.applied = listOf(COLLECTIONS_MIGRATION, "c9")
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, failure(collections.api.load()).code)
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, failure(collections.api.create("Concurso C")).code)
        assertEquals(0, collections.files.migrated)
    }

    @Test
    fun anOlderDatabaseIsBroughtUpToDateOnlyWhenItMayBeWritten() = runTest {
        val collections = Collections()
        collections.api.create("Concurso A").data()
        val claimed = collections.files.planning.memory.marker
        collections.files.applied = emptyList()
        collections.files.planning.memory.marker = null
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, failure(collections.api.load()).code)
        assertEquals(0, collections.files.migrated)

        collections.files.planning.memory.marker = claimed
        collections.api.create("Concurso B").data()
        assertEquals(1, collections.files.migrated)
    }

    @Test
    fun thePlanningFiltersItsSubjectsByTheCollectionOfTheirWorkspace() = runTest {
        val collections = Collections()
        val kept = collections.api.create("Concurso A").data().collections.single().uid
        val other = collections.api.create("Concurso B").data().collections.first { it.name == "Concurso B" }.uid
        val linked = collections.core.planning.createSubject("Álgebra").data().queue.single().uid
        collections.core.planning.createSubject("Sem workspace").data()
        collections.core.planning.linkWorkspace(linked, 1).data()
        collections.api.setMembership(1, setOf(kept)).data()

        val plan = collections.core.planning.load().data()

        assertEquals(listOf(setOf(kept), emptySet()), plan.queue.map { it.collectionUids })
        assertEquals(listOf("Concurso A", "Concurso B"), plan.collections.map { it.name })
        assertEquals(setOf(checkNotNull(collections.identity())), plan.collections.first().workspaceUids)
        assertNull(PlanFilter(collectionUid = "gone").within(plan).collectionUid)
        assertEquals(kept, PlanFilter(collectionUid = kept).within(plan).collectionUid)
    }

    @Test
    fun aCoreWithoutCollectionsAnswersThatTheyAreUnavailable() = runTest {
        assertEquals(ErrorCode.OPEN_FAILED, failure(NoCollections.load()).code)
        assertEquals(ErrorCode.OPEN_FAILED, failure(NoCollections.create("A")).code)
        assertEquals(ErrorCode.OPEN_FAILED, failure(NoCollections.setMembership(1, emptySet())).code)
    }

    @Test
    fun collectionsThatStartWithANumberAreListedByItsValue() = runTest {
        val collections = Collections()

        collections.api.create("10. Dez").data()
        collections.api.create("1. Um").data()
        val view = collections.api.create("2. Dois").data()

        assertEquals(listOf("1. Um", "2. Dois", "10. Dez"), view.names())
    }
}
