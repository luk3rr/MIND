/*
 * Filename: DefaultCoreApiTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ItemList
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceList
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.EmptyLibraryReads
import com.luk3rr.mind.core.store.EmptyNotebookReads
import com.luk3rr.mind.core.store.EmptyPracticeReads
import com.luk3rr.mind.core.store.EmptyReviewReads
import com.luk3rr.mind.core.store.EmptyStatsReads
import com.luk3rr.mind.core.store.EmptyStudyReads
import com.luk3rr.mind.core.store.EmptyTimeReads
import com.luk3rr.mind.core.store.FOLDER_NOT_CLAIMED
import com.luk3rr.mind.core.store.ItemRow
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.LibraryReads
import com.luk3rr.mind.core.store.NotebookReads
import com.luk3rr.mind.core.store.PracticeReads
import com.luk3rr.mind.core.store.PretestReads
import com.luk3rr.mind.core.store.ReviewReads
import com.luk3rr.mind.core.store.StatsReads
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.StudyReads
import com.luk3rr.mind.core.store.TimeReads
import com.luk3rr.mind.core.store.TopicReads
import com.luk3rr.mind.core.store.WRITER_ACTIVE
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private val KNOWN = KnownMigrations(app = listOf("a0"), workspace = listOf("w0", "w1"))
private const val LONG_TEXT = 500
private const val NOW = 1_773_154_800_000L
private const val MARKER = "mind-kmp-data v1\n"

private fun item(id: Int, kind: String, payload: String, hasPdf: Boolean = false) = ItemRow(
    id = id,
    kind = kind,
    subtype = if (kind == "card") "qa" else "multiple_choice",
    payloadJson = payload,
    status = "approved",
    topicId = null,
    topic = null,
    materialId = null,
    material = null,
    edited = false,
    createdAt = "2026-01-01T00:00:00.000Z",
    origin = "generated",
    sourceTitle = "Notes",
    sourcePage = 1,
    hasPdf = hasPdf,
)

private class FakeApp(
    private val applied: List<String> = KNOWN.app,
    private val rows: List<WorkspaceRow> = listOf(WorkspaceRow(1, "One", "one", "2026-01-01T00:00:00.000Z")),
) : AppStore {
    var closed = false

    override suspend fun workspaces() = rows

    override suspend fun nameKeyTaken(key: String, exceptId: Int?) = false

    override suspend fun appliedMigrations() = applied

    override fun close() {
        closed = true
    }
}

private class FakeWorkspace(
    private val applied: List<String> = KNOWN.workspace,
    private val rows: List<ItemRow> = emptyList(),
    private val states: Map<Int, CardScheduleRow> = emptyMap(),
    private val settings: Map<String, String> = emptyMap(),
) : WorkspaceStore,
    StudyReads by EmptyStudyReads,
    PracticeReads by EmptyPracticeReads,
    PretestReads by EmptyNotebookReads,
    NotebookReads by EmptyNotebookReads,
    TopicReads by EmptyNotebookReads,
    LibraryReads by EmptyLibraryReads,
    ReviewReads by EmptyReviewReads,
    TimeReads by EmptyTimeReads,
    StatsReads by EmptyStatsReads {
    var closed = false

    override suspend fun materialUid(materialId: Int): String? = null

    override suspend fun appliedMigrations() = applied

    override suspend fun items() = rows

    override suspend fun cardState(itemId: Int): CardScheduleRow? = states[itemId]

    override suspend fun item(id: Int): ItemRow? = rows.firstOrNull { it.id == id }

    override suspend fun meta(): Map<String, String> = settings

    override fun close() {
        closed = true
    }
}

/** A workspace that may be written; `write` runs the block against a recording writer. */
private class FakeWritable(private val base: FakeWorkspace = FakeWorkspace()) :
    WritableWorkspaceStore,
    WorkspaceStore by base {
    val writer = RecordingWriter()

    override suspend fun <T> write(block: WorkspaceWriter.() -> T): T = writer.block()

    override fun close() = base.close()
}

private class RecordingWriter :
    WorkspaceWriter,
    com.luk3rr.mind.core.store.LibraryWriter by NoLibraryWriter,
    com.luk3rr.mind.core.store.ReviewWriter by com.luk3rr.mind.core.study.NoReviewWriter {
    val states = mutableListOf<CardScheduleRow>()

    override fun insertAttempt(row: com.luk3rr.mind.core.store.NewAttempt): Long = 0L

    override fun releaseAttempts(ids: List<Int>, at: String) = Unit

    override fun markSeen(ids: List<Int>, at: String) = Unit

    override fun markSeenNow(ids: List<Int>, at: String) = Unit

    override fun releaseAbandoned(at: String): Int = 0

    override fun insertPretestAttempt(row: com.luk3rr.mind.core.store.NewPretestAttempt) = Unit

    override fun insertNotebookRun(materialId: Int?, at: String): Int = 0

    override fun insertErrorCard(card: com.luk3rr.mind.core.store.NewErrorCard): Int = 0

    override fun renameTopic(id: Int, name: String) = Unit

    override fun mergeTopics(sourceId: Int, targetId: Int) = Unit

    override fun deleteTopic(id: Int) = Unit

    override fun saveCardState(row: CardScheduleRow, updatedAt: String) {
        states += row
    }

    override fun addReview(entry: com.luk3rr.mind.core.store.ReviewLogRow) = Unit

    override fun lastReview(): com.luk3rr.mind.core.store.ReviewLogRow? = null

    override fun reviewedLater(review: com.luk3rr.mind.core.store.ReviewLogRow): Boolean = false

    override fun restoreCardState(row: CardScheduleRow) = Unit

    override fun deleteCardState(itemId: Int) = Unit

    override fun deleteReview(id: Long) = Unit

    override fun saveMeta(key: String, value: String) = Unit

    override fun insertSession(row: com.luk3rr.mind.core.store.NewSession) = 0L

    override fun updateSession(id: Long, endedAt: String, seconds: Int) = Unit

    override fun deleteSession(id: Long) = Unit
}

private class FakeFactory(
    val app: FakeApp = FakeApp(),
    val workspace: FakeWorkspace = FakeWorkspace(),
    var marker: String? = null,
    val writable: FakeWritable = FakeWritable(),
    private val exists: Boolean = true,
    private val failOpen: Boolean = false,
    private val lock: String? = null,
    private val alive: Boolean = true,
) : StoreFactory {
    override suspend fun openApp(dataDir: String): AppStore {
        if (failOpen) throw IllegalStateException("no app.db")
        return app
    }

    override suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore = workspace

    override suspend fun openWritableWorkspace(dataDir: String, folder: String): WritableWorkspaceStore = writable

    override suspend fun folderMarkerText(dataDir: String): String? = marker

    override suspend fun writeFolderMarker(dataDir: String, text: String) {
        marker = text
    }

    override suspend fun workspaceExists(dataDir: String, folder: String) = exists

    override suspend fun writerLockText(dataDir: String): String? = lock

    override fun processAlive(pid: Int): Boolean = alive

    override suspend fun openWritableApp(dataDir: String): AppWritableStore = error("not used")

    override suspend fun createWorkspaceFolder(dataDir: String, folder: String, createdAt: String) = Unit

    override suspend fun deleteWorkspaceFolder(dataDir: String, folder: String) = true
}

private fun api(factory: StoreFactory) = DefaultCoreApi(factory, "/data", KNOWN) { NOW }

class DefaultCoreApiTest {
    @Test
    fun listsTheWorkspacesOfAnAppDatabaseWithTheKnownMigrations() = runTest {
        val result = api(FakeFactory()).listWorkspaces()
        val list = assertIs<Result.Ok<WorkspaceList>>(result).data
        assertEquals(listOf("One"), list.workspaces.map { it.name })
    }

    @Test
    fun refusesAnAppDatabaseFromAnotherVersion() = runTest {
        val newer = FakeFactory(app = FakeApp(applied = listOf("a0", "a1")))
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, assertIs<Result.Fail>(api(newer).listWorkspaces()).error.code)
    }

    @Test
    fun answersOpenFailedWhenTheAppDatabaseCannotBeOpened() = runTest {
        val failure = assertIs<Result.Fail>(api(FakeFactory(failOpen = true)).listWorkspaces())
        assertEquals(ErrorCode.OPEN_FAILED, failure.error.code)
        assertTrue(failure.error.message.contains("no app.db"))
    }

    @Test
    fun opensAWorkspaceAndKeepsItOpen() = runTest {
        val core = api(FakeFactory())
        val first = assertIs<Result.Ok<WorkspaceSession>>(core.openWorkspace(1)).data
        assertEquals(WorkspaceSession(1, "One", readOnly = true), first)
        assertEquals(first, assertIs<Result.Ok<WorkspaceSession>>(core.openWorkspace(1)).data)
    }

    @Test
    fun refusesAWorkspaceWithAnUnknownOrMissingMigrationAndClosesIt() = runTest {
        for (applied in listOf(listOf("w0", "w1", "w2"), listOf("w0"))) {
            val workspace = FakeWorkspace(applied = applied)
            val core = api(FakeFactory(workspace = workspace))
            val failure = assertIs<Result.Fail>(core.openWorkspace(1))
            assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, failure.error.code)
            assertTrue(workspace.closed)
        }
    }

    @Test
    fun answersNotFoundForAnUnknownIdAMissingFolderOrAWorkspaceThatIsNotOpen() = runTest {
        val core = api(FakeFactory())
        assertEquals(ErrorCode.WORKSPACE_NOT_FOUND, assertIs<Result.Fail>(core.openWorkspace(9)).error.code)
        assertEquals(ErrorCode.WORKSPACE_NOT_FOUND, assertIs<Result.Fail>(core.listItems(1)).error.code)
        val missing = api(FakeFactory(exists = false))
        assertEquals(ErrorCode.WORKSPACE_NOT_FOUND, assertIs<Result.Fail>(missing.openWorkspace(1)).error.code)
    }

    @Test
    fun mapsStoredItemsToCatalogRows() = runTest {
        val rows =
            listOf(
                item(1, "card", """{"front":"F","back":"B"}"""),
                item(
                    2,
                    "question",
                    """{"statement":"S","explanation":"E","options":[],"answer":"C"}""",
                    hasPdf = true,
                ),
                item(3, "card", """{"front":"${"x".repeat(LONG_TEXT)}","back":7}"""),
                item(4, "card", "not json"),
                item(5, "card", """{"front":{"a":1}}"""),
            )
        val core = api(FakeFactory(workspace = FakeWorkspace(rows = rows)))
        core.openWorkspace(1)
        val items = assertIs<Result.Ok<ItemList>>(core.listItems(1)).data.items
        assertEquals(listOf("F" to "B", "S" to "E"), items.take(2).map { it.front to it.back })
        assertTrue(items[1].hasPdf)
        assertEquals(400, items[2].front.length)
        assertEquals("7", items[2].back)
        assertEquals("" to "", items[3].front to items[3].back)
        assertEquals("""{"a":1}""", items[4].front)
    }

    @Test
    fun closesEveryStore() = runTest {
        val factory = FakeFactory()
        val core = api(factory)
        core.openWorkspace(1)
        core.close()
        assertTrue(factory.workspace.closed)
        assertTrue(factory.app.closed)
    }

    private val activeLock =
        """{"app":"electron","pid":4242,"startedAt":"2026-01-01T00:00:00.000Z","version":"0.10.0"}"""

    @Test
    fun warnsWhenAnotherAppHoldsALiveLock() = runTest {
        val core = api(FakeFactory(lock = activeLock, alive = true, marker = MARKER))
        val first = assertIs<Result.Ok<WorkspaceSession>>(core.openWorkspace(1))
        assertEquals(listOf(WRITER_ACTIVE), first.warnings)
        assertTrue(first.data.readOnly)
        val again = assertIs<Result.Ok<WorkspaceSession>>(core.openWorkspace(1))
        assertEquals(listOf(WRITER_ACTIVE), again.warnings)
    }

    @Test
    fun ignoresAStaleAMissingOrAnInvalidLock() = runTest {
        val cases =
            listOf(
                FakeFactory(lock = activeLock, alive = false, marker = MARKER),
                FakeFactory(lock = null, marker = MARKER),
                FakeFactory(lock = "not json", alive = true, marker = MARKER),
                FakeFactory(lock = """{"app":"electron"}""", alive = true, marker = MARKER),
            )
        for (factory in cases) {
            val result = assertIs<Result.Ok<WorkspaceSession>>(api(factory).openWorkspace(1))
            assertTrue(result.warnings.isEmpty())
        }
    }

    @Test
    fun aFailureCarriesNoWarning() = runTest {
        val failure = api(FakeFactory(lock = activeLock)).openWorkspace(9)
        assertIs<Result.Fail>(failure)
    }

    @Test
    fun aFolderWithoutTheMarkerOpensReadOnlyWithAWarning() = runTest {
        val result = assertIs<Result.Ok<WorkspaceSession>>(api(FakeFactory()).openWorkspace(1))
        assertTrue(result.data.readOnly)
        assertEquals(listOf(FOLDER_NOT_CLAIMED), result.warnings)
    }

    @Test
    fun aFolderWithTheMarkerOpensForWritingWithoutWarning() = runTest {
        val factory = FakeFactory(marker = MARKER)
        val result = assertIs<Result.Ok<WorkspaceSession>>(api(factory).openWorkspace(1))
        assertEquals(false, result.data.readOnly)
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun aMarkerThatIsNotOursDoesNotUnlockWriting() = runTest {
        val factory = FakeFactory(marker = "something else\n")
        assertTrue(assertIs<Result.Ok<WorkspaceSession>>(api(factory).openWorkspace(1)).data.readOnly)
    }

    @Test
    fun writingInAReadOnlySessionIsRefusedAndNothingIsWritten() = runTest {
        val factory = FakeFactory()
        val core = api(factory)
        core.openWorkspace(1)
        val result = core.writing(1) { store ->
            store.write { saveCardState(CardScheduleRow(1, "{}", "d", 0, 0, 0), "t") }.let { Result.Ok(Unit) }
        }
        val failure = assertIs<Result.Fail>(result)
        assertEquals(ErrorCode.VALIDATION_ERROR, failure.error.code)
        assertEquals("A gravação ainda não foi liberada nesta pasta.", failure.error.message)
        assertTrue(factory.writable.writer.states.isEmpty())
    }

    @Test
    fun claimingTheFolderWritesTheMarkerAndReopensForWriting() = runTest {
        val factory = FakeFactory()
        val core = api(factory)
        core.openWorkspace(1)
        val claimed = assertIs<Result.Ok<WorkspaceSession>>(core.claimDataFolder(1))
        assertEquals(false, claimed.data.readOnly)
        assertTrue(factory.workspace.closed)
        assertEquals(MARKER, factory.marker)
        val written = core.writing(1) { store ->
            store.write { saveCardState(CardScheduleRow(1, "{}", "d", 0, 0, 0), "t") }
            Result.Ok(Unit)
        }
        assertIs<Result.Ok<Unit>>(written)
        assertEquals(1, factory.writable.writer.states.size)
    }

    @Test
    fun claimingAWorkspaceThatIsNotOpenFails() = runTest {
        val failure = assertIs<Result.Fail>(api(FakeFactory()).claimDataFolder(1))
        assertEquals(ErrorCode.WORKSPACE_NOT_FOUND, failure.error.code)
    }

    @Test
    fun aFailureWhileWritingBecomesOpenFailed() = runTest {
        val core = api(FakeFactory(marker = MARKER))
        core.openWorkspace(1)
        val result = core.writing<Unit>(1) { error("disk full") }
        val failure = assertIs<Result.Fail>(result)
        assertEquals(ErrorCode.OPEN_FAILED, failure.error.code)
        assertTrue(failure.error.message.contains("disk full"))
    }

    @Test
    fun aWorkspaceOpenedBeforeTheClaimIsReopenedForWritingOnTheNextOpen() = runTest {
        val factory = FakeFactory()
        val core = api(factory)
        core.openWorkspace(1)
        factory.marker = MARKER
        assertEquals(false, assertIs<Result.Ok<WorkspaceSession>>(core.openWorkspace(1)).data.readOnly)
        assertTrue(factory.workspace.closed)
    }

    @Test
    fun aMarkedFolderWithALiveLockOfAnotherAppStaysReadOnly() = runTest {
        val factory = FakeFactory(lock = activeLock, alive = true, marker = MARKER)
        val result = assertIs<Result.Ok<WorkspaceSession>>(api(factory).openWorkspace(1))
        assertTrue(result.data.readOnly)
        assertEquals(listOf(WRITER_ACTIVE), result.warnings)
    }
}

/** A library writer for fakes that never touch materials. */
private object NoLibraryWriter : com.luk3rr.mind.core.store.LibraryWriter {
    override fun renameMaterial(id: Int, title: String) = Unit

    override fun setSubject(id: Int, subject: String?) = Unit

    override fun updateChunk(id: Int, role: String?, startsUnit: Int?) = Unit

    override fun renumberUnits(materialId: Int) = Unit

    override fun deleteMaterial(id: Int) = Unit
}
