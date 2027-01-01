/*
 * Filename: CoreApi.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.analysis.AnalysisService
import com.luk3rr.mind.core.assist.AssistService
import com.luk3rr.mind.core.backup.BackupService
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.clock.UTC
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ItemList
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceList
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.generation.GenerationService
import com.luk3rr.mind.core.images.ImageService
import com.luk3rr.mind.core.importing.ImportFormats
import com.luk3rr.mind.core.importing.ImportService
import com.luk3rr.mind.core.ingestion.MaterialImportService
import com.luk3rr.mind.core.jobs.JobRunner
import com.luk3rr.mind.core.listing.sortedByName
import com.luk3rr.mind.core.llm.AppModelBook
import com.luk3rr.mind.core.llm.GuardedProvider
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.OpenRouterProvider
import com.luk3rr.mind.core.mentions.MentionsApi
import com.luk3rr.mind.core.mentions.NoMentions
import com.luk3rr.mind.core.settings.HttpFetch
import com.luk3rr.mind.core.settings.KeyStore
import com.luk3rr.mind.core.settings.OPENROUTER_URL
import com.luk3rr.mind.core.settings.SettingsService
import com.luk3rr.mind.core.store.FOLDER_NOT_CLAIMED
import com.luk3rr.mind.core.store.FolderGuard
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WRITER_ACTIVE
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.store.WriterLock
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.core.study.ReviewOutcome
import com.luk3rr.mind.core.study.StudyService
import com.luk3rr.mind.core.sync.CorePlanningLog
import com.luk3rr.mind.core.sync.CoreWorkspaceCatalog
import com.luk3rr.mind.core.sync.PlanningLog
import com.luk3rr.mind.core.sync.WorkspaceCatalog
import com.luk3rr.mind.core.time.TimeEngines
import com.luk3rr.mind.core.workspaces.TextNormalizer
import com.luk3rr.mind.core.workspaces.WorkspaceRegistry

/** What the person gets after opening a workspace. */
data class WorkspaceSession(val workspaceId: Int, val name: String, val readOnly: Boolean)

private const val DAY_MS = 86_400_000L

/** The use cases of the skeleton (the contract of the multiplatform core, in process). */
interface CoreApi {
    /** The study channels: `study:*` and `today:summary`. */
    val study: StudyApi

    /** The study timer: `time:state`, `start`, `pause`, `resume`, `stop`, `activity` and `blur`. */
    val time: TimeApi

    /** The reports of the timer: the intervals, the statistics and the settings. */
    val timeReport: TimeReportApi

    /** The study day [daysAgo] days before today, as `yyyy-mm-dd`. */
    fun studyDay(daysAgo: Int): String = error("not available here")

    /** The facts the study metrics are computed from. */
    val metrics: MetricsApi get() = NoMetrics

    /** The statistics: `stats:overview`, `stats:calibration` and `stats:materials`. */
    val stats: StatsApi

    /** The practice of questions: `practice:*`. */
    val practice: PracticeApi

    /** The pre-test: `pretest:*`. */
    val pretest: PretestApi

    /** The error notebook: `errors:list` and `errors:makeCard`. */
    val notebook: NotebookApi

    /** The topics: `topics:*`. */
    val topics: TopicsApi

    /** Creating, renaming and removing workspaces. */
    val workspaces: WorkspacesApi

    /** The library: materials, their chunks and the search. */
    val library: LibraryApi

    /** The tags of the materials. */
    val tags: MaterialTagApi

    /** The review of generated items. */
    val review: ReviewApi

    /** Items written by hand. */
    val authoring: AuthoringApi

    /** The pictures of items. */
    val images: ImageApi

    /** The import of spreadsheets of items. */
    val imports: ImportApi

    /** The backup of a workspace and the workspace made from one. */
    val backup: BackupApi

    /** The settings of the model provider. */
    val settings: SettingsApi

    /** The help of the model with an item. */
    val assist: AssistApi

    /** Adding files as materials. */
    val materials: MaterialImportApi get() = error("not available here")

    /** The generation of items from materials and topics. */
    val generation: GenerationApi get() = error("not available here")

    /** The questions asked to the materials. */
    val chat: ChatApi get() = error("not available here")

    /** Starting from nothing in an empty data folder. */
    val dataFolder: DataFolderApi get() = NoDataFolder

    /** The notice of new versions of the app. */
    val updates: UpdateApi get() = error("not available here")

    /** The items written from a passage marked in the reader. */
    val selection: SelectionApi get() = error("not available here")

    /** The reader of the original PDF files. */
    val reader: ReaderApi get() = error("not available here")

    /** The drawings on the pages of the documents. */
    val ink: InkApi get() = NoInk

    /** The study planning, above the workspaces. */
    val planning: PlanningApi get() = NoPlanning

    /** What a description can mention: materials, books, cards and subjects. */
    val mentions: MentionsApi get() = NoMentions

    /** The newest migration each database of the data folder knows, by database (app, workspace, planning...). */
    val schemaVersions: Map<String, String> get() = emptyMap()

    /** The collections: named groups of workspaces, above the workspaces. */
    val collections: CollectionsApi get() = NoCollections

    /** The catalog of books of a folder, above the workspaces. */
    val acervo: AcervoApi get() = NoAcervo

    /** Mirrors `workspace:list`. */
    suspend fun listWorkspaces(): Result<WorkspaceList>

    /**
     * Opens a workspace after checking its migrations. The session is read-only (with the warning
     * `FOLDER_NOT_CLAIMED`) until the data folder carries the marker of the app.
     */
    suspend fun openWorkspace(workspaceId: Int): Result<WorkspaceSession>

    /**
     * Whether a workspace that failed to open only needs the claim: it is of an earlier version, which has to be
     * written to be read, and the folder has no marker yet.
     */
    suspend fun needsClaimToOpen(workspaceId: Int): Boolean = false

    /**
     * Marks the data folder as the app's own copy, after the person confirmed, and reopens the workspace to write. The
     * workspace is either open or one for which [needsClaimToOpen] says so.
     */
    suspend fun claimDataFolder(workspaceId: Int): Result<WorkspaceSession>

    /** Mirrors `items:list`; the workspace must be open. */
    suspend fun listItems(workspaceId: Int): Result<ItemList>

    /** Like `study:next` with `itemId`: one card with the preview of each rating; the workspace must be open. */
    suspend fun cardView(workspaceId: Int, itemId: Int): Result<CardView>

    /** What a rating would do to the card, computed but not saved; the workspace must be open. */
    suspend fun previewReview(workspaceId: Int, itemId: Int, rating: Rating): Result<ReviewOutcome>
}

/**
 * The rules of the core over the stores. A workspace opens for writing only when the data folder carries the
 * marker of the app and no other app holds a live lock on it; otherwise it is read-only.
 */
class DefaultCoreApi(
    private val factory: StoreFactory,
    private val dataDir: String,
    known: KnownMigrations,
    tzOffset: TzOffset = UTC,
    ids: IdSource = RandomIds,
    private val normalizer: TextNormalizer = TextNormalizer.None,
    formats: ImportFormats = ImportFormats.None,
    private val appVersion: String = "0.0.0",
    private val http: HttpFetch = HttpFetch.None,
    private val llmBaseUrl: String = OPENROUTER_URL,
    /** A model provider that replaces OpenRouter (tests and offline runs). */
    private val model: LlmProvider? = null,
    /** Downloads web pages, when the platform can. */
    private val webPages: com.luk3rr.mind.core.ingestion.WebPages? = null,
    /** Reads the kinds of file beyond plain text (PDF, Word), when the platform can. */
    private val extractor: com.luk3rr.mind.core.ingestion.MaterialExtractor? = null,
    /** Opens a file in the application of the system, when the platform can. */
    private val opener: com.luk3rr.mind.core.library.FileOpener? = null,
    /** Reads and draws PDF files, when the platform can. */
    private val pdfs: com.luk3rr.mind.core.reader.PdfDocuments? = null,
    /** Opens web pages in the browser of the system, when the platform can. */
    private val links: LinkOpener? = null,
    /** Reads the folder of the book catalog, when the platform can. */
    private val bookFiles: com.luk3rr.mind.core.acervo.BookFiles? = null,
    nowMs: Clock,
) : CoreApi,
    AutoCloseable {
    private val cards = StudyService(nowMs)
    private val writer = WriterGuard(factory, dataDir)
    private val folder = FolderGuard(factory, dataDir)
    private val stores = OpenWorkspaces(factory, dataDir, known) { Iso.format(nowMs()) }

    override val study: StudyApi = StudyApiImpl(stores, nowMs, tzOffset)
    private val acervoSession =
        com.luk3rr.mind.core.acervo.AcervoSession(
            com.luk3rr.mind.core.acervo.AcervoDatabase(factory, dataDir, known.acervo, nowMs),
            nowMs,
        ) { folder.claimed() && !writer.active() }
    private val timers =
        TimeEngines(stores, nowMs, tzOffset, com.luk3rr.mind.core.time.BookTime(acervoSession, ids, nowMs, tzOffset))
    override val time: TimeApi = TimeApiImpl(timers)
    override val stats: StatsApi = StatsApiImpl(stores, nowMs, tzOffset)
    override val metrics: MetricsApi = MetricsService(this, stores, acervoSession, nowMs, tzOffset)
    private val studyDayAgo: (Int) -> String = { StudyDay.of(nowMs() - it * DAY_MS, tzOffset) }
    override fun studyDay(daysAgo: Int): String = studyDayAgo(daysAgo)
    override val practice: PracticeApi = PracticeApiImpl(stores, nowMs, tzOffset)
    override val pretest: PretestApi = PretestApiImpl(stores, nowMs, tzOffset, ids)
    override val notebook: NotebookApi = NotebookApiImpl(stores, nowMs)
    override val topics: TopicsApi = TopicsApiImpl(stores)

    private val registry =
        WorkspaceRegistry(factory, dataDir, stores, timers, nowMs, ids, normalizer) {
            folder.claimed() && !writer.active()
        }
    override val timeReport: TimeReportApi = TimeReportApiImpl(stores, timers, registry)

    private val collectionsArchiver =
        com.luk3rr.mind.core.collections.CollectionsArchiver(factory.collectionsCopies(dataDir), appVersion, nowMs)
    private val collectionsSession =
        com.luk3rr.mind.core.collections.CollectionsSession(
            com.luk3rr.mind.core.collections.CollectionsDatabase(
                factory,
                dataDir,
                known.collections,
                nowMs,
                collectionsArchiver::keepBeforeMigrating,
            ),
            nowMs,
        ) { folder.claimed() && !writer.active() }
    override val ink: InkApi =
        InkApiImpl(com.luk3rr.mind.core.ink.InkService(stores, acervoSession, nowMs))
    private val acervoService =
        bookFiles?.let { com.luk3rr.mind.core.acervo.AcervoService(acervoSession, it, pdfs, ids, tzOffset, nowMs) }
    override val acervo: AcervoApi = acervoService?.let { service ->
        val reader = pdfs?.let { documents ->
            BookReaderApiImpl(
                com.luk3rr.mind.core.acervo.BookReader(
                    service,
                    documents,
                    com.luk3rr.mind.core.reader.PdfReading(documents, normalizer),
                ),
            )
        } ?: NoBookReader
        AcervoApiImpl(service, reader, bookFiles?.fixedRoot)
    } ?: NoAcervo
    private val identities = com.luk3rr.mind.core.planning.PlanningDevice(factory, dataDir, stores, registry, ids)
    private val collectionsService =
        com.luk3rr.mind.core.collections.CollectionsService(collectionsSession, identities, ids)

    override val workspaces: WorkspacesApi = WorkspacesLeavingCollections(registry, identities, collectionsService)
    override val collections: CollectionsApi =
        CollectionsApiImpl(
            collectionsService,
            com.luk3rr.mind.core.collections.CollectionsBackupApiImpl(
                com.luk3rr.mind.core.collections.CollectionsBackup(collectionsSession, collectionsArchiver),
                com.luk3rr.mind.core.collections.CollectionsImporter(
                    collectionsSession,
                    collectionsArchiver,
                    identities,
                    collectionsService,
                    com.luk3rr.mind.core.collections.CollectionsSurroundings(
                        factory.workspaceArchives(dataDir),
                        known,
                        nowMs,
                    ),
                ),
            ),
        )

    private val originalPath: suspend (Int, String) -> String? = { workspaceId, storedPath ->
        stores.folderOf(workspaceId)?.let { factory.originalFile(dataDir, it, storedPath) }
    }
    private val originals = com.luk3rr.mind.core.library.OriginalFiles(stores, originalPath, opener)

    private val covers = com.luk3rr.mind.core.library.MaterialCovers(stores, originalPath, pdfs) {
        factory.coverFiles(dataDir, it)
    }

    override val library: LibraryApi = LibraryApiImpl(stores, originals, covers) { workspaceId, storedPath ->
        stores.folderOf(workspaceId)?.let { factory.deleteMaterialFolder(dataDir, it, storedPath) }
    }

    override val tags: MaterialTagApi = MaterialTagApiImpl(stores)

    private val pictures = ImageService(
        { workspaceId -> stores.folderOf(workspaceId)?.let { factory.imageFiles(dataDir, it) } },
        nowMs,
    )
    override val review: ReviewApi = ReviewApiImpl(stores, nowMs, pictures)
    override val authoring: AuthoringApi = AuthoringApiImpl(stores, normalizer, nowMs, pictures)
    override val images: ImageApi = ImageApiImpl(stores, pictures)
    override val reader: ReaderApi by lazy {
        ReaderApiImpl(
            com.luk3rr.mind.core.reader.ReaderService(
                stores,
                originalPath,
                pdfs,
                pictures,
                normalizer,
                nowMs,
                tzOffset,
            ),
        )
    }
    override val settings: SettingsApi by lazy {
        SettingsApiImpl(
            stores,
            registry,
            SettingsService(factory.keyStore(dataDir) ?: KeyStore.None, http, llmBaseUrl, nowMs),
        )
    }
    private val book by lazy { AppModelBook(stores, registry, factory.keyStore(dataDir) ?: KeyStore.None, nowMs) }
    private val provider: LlmProvider by lazy {
        GuardedProvider(
            model ?: OpenRouterProvider(factory.keyStore(dataDir) ?: KeyStore.None, http, llmBaseUrl),
            book,
        )
    }
    override val assist: AssistApi by lazy { AssistApiImpl(stores, AssistService(provider, book, normalizer)) }
    private val jobs = JobRunner(stores, nowMs)
    override val chat: ChatApi by lazy {
        ChatApiImpl(
            com.luk3rr.mind.core.chat.ChatService(
                stores,
                provider,
                book,
                { com.luk3rr.mind.core.authoring.normalizeForQuote(it, normalizer) },
                nowMs,
            ),
        )
    }
    override val materials: MaterialImportApi by lazy {
        val analysis = AnalysisService(stores, jobs, provider, book, nowMs)
        val imports = MaterialImportService(
            stores,
            jobs,
            nowMs,
            ids,
            { workspaceId, path, bytes ->
                stores.folderOf(workspaceId)?.let { factory.writeMaterialFile(dataDir, it, path, bytes) }
            },
            extractor,
            webPages,
            onIndexed = { workspaceId, materialId -> analysis.start(workspaceId, materialId, automatic = true) },
        )
        MaterialImportApiImpl(imports, analysis, jobs) { workspaceId ->
            stores.reading(workspaceId) { store ->
                Result.Ok(
                    store.materials().mapNotNull { material ->
                        originalPath(workspaceId, material.storedPath)?.let { material.id to it }
                    },
                )
            }
        }
    }
    override val dataFolder: DataFolderApi by lazy { DataFolderApiImpl(factory, dataDir, folder, nowMs) }
    override val updates: UpdateApi by lazy {
        UpdateApiImpl(stores, registry, com.luk3rr.mind.core.update.UpdateService(http, appVersion, nowMs), links)
    }
    override val selection: SelectionApi by lazy {
        SelectionApiImpl(stores, com.luk3rr.mind.core.generation.SelectionService(provider, book, normalizer))
    }
    override val generation: GenerationApi by lazy {
        GenerationApiImpl(stores, GenerationService(stores, jobs, provider, book, normalizer, nowMs))
    }
    private val planningArchiver =
        com.luk3rr.mind.core.planning.PlanningArchiver(factory.planningCopies(dataDir), appVersion, nowMs)
    private val planningSession =
        com.luk3rr.mind.core.planning.PlanningSession(
            com.luk3rr.mind.core.planning.PlanningDatabase(
                factory,
                dataDir,
                known.planning,
                nowMs,
                planningArchiver::keepBeforeMigrating,
            ),
            nowMs,
            tzOffset,
            com.luk3rr.mind.core.planning.PlanningDevice(factory, dataDir, stores, registry, ids),
            ids,
            collectionsService::refs,
        ) { folder.claimed() && !writer.active() }
    override val schemaVersions: Map<String, String> = mapOf(
        "app" to known.app.lastOrNull().orEmpty(),
        "workspace" to known.workspace.lastOrNull().orEmpty(),
        "planning" to known.planning.lastOrNull().orEmpty(),
        "collections" to known.collections.lastOrNull().orEmpty(),
        "acervo" to known.acervo.lastOrNull().orEmpty(),
    )

    override val planning: PlanningApi = PlanningApiImpl(
        com.luk3rr.mind.core.planning.PlanningService(planningSession, ids),
        com.luk3rr.mind.core.planning.BoardService(planningSession, ids),
        com.luk3rr.mind.core.planning.DetailService(planningSession, ids),
        PlanningBackupApiImpl(
            com.luk3rr.mind.core.planning.PlanningBackup(planningSession, planningArchiver),
            com.luk3rr.mind.core.planning.PlanningImporter(
                planningSession,
                planningArchiver,
                com.luk3rr.mind.core.planning.ImportSurroundings(
                    factory.workspaceArchives(dataDir),
                    known,
                    nowMs,
                    tzOffset,
                ),
            ),
        ),
    )
    override val mentions: MentionsApi =
        com.luk3rr.mind.core.mentions.MentionCatalog(factory, dataDir, stores, identities, { planning }, { acervo })

    private val backups: BackupService by lazy {
        BackupService(
            registry,
            factory.workspaceArchives(dataDir),
            known,
            appVersion,
            nowMs,
            com.luk3rr.mind.core.planning.PlanningDevice(factory, dataDir, stores, registry, ids)::renewIfShared,
        )
    }
    override val backup: BackupApi by lazy { BackupApiImpl(backups) }
    override val imports: ImportApi =
        ImportApiImpl(stores, ImportService(normalizer, nowMs, ids, formats, pictures))

    /** The study planning as synchronization sees it. */
    val syncPlanning: PlanningLog = CorePlanningLog(planningSession, known.planning.lastOrNull().orEmpty())

    /** The collections of workspaces as synchronization sees them. */
    val syncCollections: com.luk3rr.mind.core.sync.CollectionsLog =
        com.luk3rr.mind.core.sync.CoreCollectionsLog(collectionsSession, known.collections.lastOrNull().orEmpty())

    /** The catalog of books as synchronization sees it. */
    val syncAcervo: com.luk3rr.mind.core.sync.AcervoLog =
        acervoService?.let { service ->
            com.luk3rr.mind.core.acervo.CoreAcervoLog(
                acervoSession,
                service,
                checkNotNull(bookFiles),
                known.acervo.lastOrNull().orEmpty(),
            )
        } ?: com.luk3rr.mind.core.sync.NoAcervoLog

    /** The workspaces as synchronization sees them; closing one here also closes the store the core keeps open. */
    val syncCatalog: WorkspaceCatalog = CoreWorkspaceCatalog(factory, dataDir, stores, registry) { backups.keep(it) }

    /** What the stores of this core commit, for live synchronization. */
    val syncWrites: kotlinx.coroutines.flow.Flow<com.luk3rr.mind.core.sync.WriteSignal> = factory.writes

    override suspend fun listWorkspaces(): Result<WorkspaceList> {
        val writable = folder.claimed() && !writer.active()
        return stores.withApp {
            if (writable) stores.upgradeApp()
            val store = stores.appStore()
            stores.appMigrationProblem(store.appliedMigrations())
                ?: run {
                    val (archived, active) = store.workspaces()
                        // The compatibility forms of letters (full width, ligatures) sort as the plain ones.
                        .sortedByName { normalizer.nfkc(it.name) }
                        .map { WorkspaceInfo(it.id, it.name, it.createdAt, it.archivedAt) }
                        .partition { it.archivedAt != null }
                    Result.Ok(WorkspaceList(active, archived))
                }
        }
    }

    override suspend fun openWorkspace(workspaceId: Int): Result<WorkspaceSession> {
        val claimed = folder.claimed()
        val locked = writer.active()
        val writable = claimed && !locked
        val result =
            stores[workspaceId]?.takeIf { it.writable == writable }?.let { Result.Ok(it.session(workspaceId)) }
                ?: stores.withApp { app ->
                    val row = app.workspaces().firstOrNull { it.id == workspaceId }
                    when {
                        row == null -> fail(ErrorCode.WORKSPACE_NOT_FOUND, "Workspace não encontrado.")

                        !factory.workspaceExists(dataDir, row.folder) ->
                            fail(ErrorCode.WORKSPACE_NOT_FOUND, "A pasta do workspace não existe.")

                        else -> stores.openChecked(row, writable)
                    }
                }
        if (result is Result.Ok && writable) jobs.recover(workspaceId)
        return withWarnings(result, claimed, locked)
    }

    override suspend fun needsClaimToOpen(workspaceId: Int): Boolean {
        if (folder.claimed()) return false
        val answer = stores.withApp { app ->
            val row = app.workspaces().firstOrNull { it.id == workspaceId }
            Result.Ok(
                row != null && factory.workspaceExists(dataDir, row.folder) && stores.isOlderWorkspace(row.folder),
            )
        }
        return (answer as? Result.Ok)?.data == true
    }

    override suspend fun claimDataFolder(workspaceId: Int): Result<WorkspaceSession> {
        val current = stores[workspaceId]
        if (current?.writable == true) return Result.Ok(current.session(workspaceId))
        val locked = writer.active()
        val result = stores.withApp { app ->
            val row = app.workspaces().firstOrNull { it.id == workspaceId }
                ?: return@withApp fail(ErrorCode.WORKSPACE_NOT_FOUND, "Workspace não encontrado.")
            // A workspace that is not open is only claimed when being of an older version kept it from opening.
            if (current == null && !stores.isOlderWorkspace(row.folder)) {
                return@withApp fail(ErrorCode.WORKSPACE_NOT_FOUND, NOT_OPEN)
            }
            folder.claim()
            stores.openChecked(row, writable = !locked)
        }
        if (result is Result.Ok && !locked) jobs.recover(workspaceId)
        return withWarnings(result, claimed = true, locked = locked)
    }

    override suspend fun listItems(workspaceId: Int): Result<ItemList> {
        val store =
            stores[workspaceId]?.store
                ?: return fail(ErrorCode.WORKSPACE_NOT_FOUND, "Abra o workspace antes de listar os itens.")
        return Result.Ok(ItemList(store.items().map(ItemCatalog::toInfo)))
    }

    override suspend fun cardView(workspaceId: Int, itemId: Int): Result<CardView> =
        withOpen(workspaceId) { cards.cardView(it, itemId) }

    override suspend fun previewReview(workspaceId: Int, itemId: Int, rating: Rating): Result<ReviewOutcome> =
        withOpen(workspaceId) { cards.previewReview(it, itemId, rating) }

    private suspend fun <T> withOpen(workspaceId: Int, block: suspend (WorkspaceStore) -> Result<T>): Result<T> {
        val store = stores[workspaceId]?.store ?: return fail(ErrorCode.WORKSPACE_NOT_FOUND, NOT_OPEN)
        return block(store)
    }

    /** Runs a use case that writes; see [OpenWorkspaces.writing]. */
    suspend fun <T> writing(workspaceId: Int, block: suspend (WritableWorkspaceStore) -> Result<T>): Result<T> =
        stores.writing(workspaceId, block)

    override fun close() {
        jobs.close()
        planningSession.close()
        collectionsSession.close()
        acervoSession.close()
        registry.close()
        stores.close()
        (extractor as? AutoCloseable)?.close()
        (pdfs as? AutoCloseable)?.close()
    }
}

/** Adds the warnings that explain why a session is read-only. */
private fun withWarnings(
    result: Result<WorkspaceSession>,
    claimed: Boolean,
    locked: Boolean,
): Result<WorkspaceSession> {
    if (result !is Result.Ok) return result
    val warnings = buildList {
        if (!claimed) add(FOLDER_NOT_CLAIMED)
        if (locked) add(WRITER_ACTIVE)
    }
    return if (warnings.isEmpty()) result else result.copy(warnings = result.warnings + warnings)
}

/** Decides whether another app may be writing the data folder, from the lock file it leaves there. */
private class WriterGuard(private val factory: StoreFactory, private val dataDir: String) {
    /** Whether a valid lock names a process that is still running. */
    suspend fun active(): Boolean {
        val lock = factory.writerLockText(dataDir)?.let(WriterLock::parse) ?: return false
        return factory.processAlive(lock.pid)
    }
}
