/*
 * Filename: ScenarioReplay.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLITE_DATA_INTEGER
import androidx.sqlite.SQLITE_DATA_NULL
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.AnalyzeOutput
import com.luk3rr.mind.core.contract.AssistInput
import com.luk3rr.mind.core.contract.AssistProposal
import com.luk3rr.mind.core.contract.BulkInput
import com.luk3rr.mind.core.contract.BulkResult
import com.luk3rr.mind.core.contract.Calibration
import com.luk3rr.mind.core.contract.CancelOutput
import com.luk3rr.mind.core.contract.CardCreated
import com.luk3rr.mind.core.contract.ChatAskInput
import com.luk3rr.mind.core.contract.ChatCleared
import com.luk3rr.mind.core.contract.ChatHistory
import com.luk3rr.mind.core.contract.ChatReply
import com.luk3rr.mind.core.contract.ChunkInfo
import com.luk3rr.mind.core.contract.ChunkLabelInput
import com.luk3rr.mind.core.contract.ChunkPage
import com.luk3rr.mind.core.contract.ChunksInput
import com.luk3rr.mind.core.contract.Contract
import com.luk3rr.mind.core.contract.CostInput
import com.luk3rr.mind.core.contract.CostOutput
import com.luk3rr.mind.core.contract.CreateItemInput
import com.luk3rr.mind.core.contract.CreatedItem
import com.luk3rr.mind.core.contract.DiscardedFlag
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorsList
import com.luk3rr.mind.core.contract.ErrorsListInput
import com.luk3rr.mind.core.contract.GenerationEstimate
import com.luk3rr.mind.core.contract.GenerationRequest
import com.luk3rr.mind.core.contract.GenerationRunInput
import com.luk3rr.mind.core.contract.ImageData
import com.luk3rr.mind.core.contract.ImageGetInput
import com.luk3rr.mind.core.contract.ImageStats
import com.luk3rr.mind.core.contract.ImageSweepInput
import com.luk3rr.mind.core.contract.ImageSweepOutput
import com.luk3rr.mind.core.contract.MakeCardInput
import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.MaterialImportOutput
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialRenameInput
import com.luk3rr.mind.core.contract.MaterialStats
import com.luk3rr.mind.core.contract.MaterialSubjectInput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.OpenFeedbackInput
import com.luk3rr.mind.core.contract.OpenFeedbackOutput
import com.luk3rr.mind.core.contract.PendingCount
import com.luk3rr.mind.core.contract.PracticeAnswerInput
import com.luk3rr.mind.core.contract.PracticeAnswerOutput
import com.luk3rr.mind.core.contract.PracticeCounts
import com.luk3rr.mind.core.contract.PracticeCountsInput
import com.luk3rr.mind.core.contract.PracticeNextInput
import com.luk3rr.mind.core.contract.PracticeNextOutput
import com.luk3rr.mind.core.contract.PracticeSaveSettingsInput
import com.luk3rr.mind.core.contract.PracticeSettingsInfo
import com.luk3rr.mind.core.contract.PracticeSettingsPair
import com.luk3rr.mind.core.contract.PretestAnswerInput
import com.luk3rr.mind.core.contract.PretestHistory
import com.luk3rr.mind.core.contract.PretestHistoryInput
import com.luk3rr.mind.core.contract.PretestRound
import com.luk3rr.mind.core.contract.PretestStartInput
import com.luk3rr.mind.core.contract.PretestSummary
import com.luk3rr.mind.core.contract.PretestSummaryInput
import com.luk3rr.mind.core.contract.ReleaseBlockInput
import com.luk3rr.mind.core.contract.ReleaseBlockOutput
import com.luk3rr.mind.core.contract.ReleasedCount
import com.luk3rr.mind.core.contract.ResolveSourceInput
import com.luk3rr.mind.core.contract.ResolvedSource
import com.luk3rr.mind.core.contract.RestoredStatus
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewDetail
import com.luk3rr.mind.core.contract.ReviewEditInput
import com.luk3rr.mind.core.contract.ReviewIdsInput
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.core.contract.ReviewItemInput
import com.luk3rr.mind.core.contract.ReviewList
import com.luk3rr.mind.core.contract.ReviewListInput
import com.luk3rr.mind.core.contract.ReviewResult
import com.luk3rr.mind.core.contract.ReviewRunInput
import com.luk3rr.mind.core.contract.RunList
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.core.contract.SearchInput
import com.luk3rr.mind.core.contract.SearchOutput
import com.luk3rr.mind.core.contract.SelectionEstimate
import com.luk3rr.mind.core.contract.SelectionRequest
import com.luk3rr.mind.core.contract.SelectionResult
import com.luk3rr.mind.core.contract.SessionList
import com.luk3rr.mind.core.contract.SetConsentInput
import com.luk3rr.mind.core.contract.SettingsSaveInput
import com.luk3rr.mind.core.contract.SettingsView
import com.luk3rr.mind.core.contract.StatsCalibrationInput
import com.luk3rr.mind.core.contract.StatsOverview
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.core.contract.StudyNextInput
import com.luk3rr.mind.core.contract.StudyNextOutput
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudySaveSettingsInput
import com.luk3rr.mind.core.contract.StudySettingsInfo
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.StudyUndoOutput
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeDeleteSessionInput
import com.luk3rr.mind.core.contract.TimeSaveSettingsInput
import com.luk3rr.mind.core.contract.TimeSessionsInput
import com.luk3rr.mind.core.contract.TimeSettings
import com.luk3rr.mind.core.contract.TimeStartInput
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStats
import com.luk3rr.mind.core.contract.TimeStatsInput
import com.luk3rr.mind.core.contract.TodayStudy
import com.luk3rr.mind.core.contract.TodaySummary
import com.luk3rr.mind.core.contract.TopicDeleteInput
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.TopicList
import com.luk3rr.mind.core.contract.TopicMergeInput
import com.luk3rr.mind.core.contract.TopicRenameInput
import com.luk3rr.mind.core.contract.UpdateCheck
import com.luk3rr.mind.core.contract.UpdateDismissInput
import com.luk3rr.mind.core.contract.UpdateEnabledInput
import com.luk3rr.mind.core.contract.UpdateState
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceList
import com.luk3rr.mind.core.contract.WorkspaceListInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.WorkspaceRenameInput
import com.luk3rr.mind.core.ingestion.MaterialFile
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.KnownMigrations
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.Instant
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

private const val SQLITE_OPEN_READ = 1
private const val UUID_TAIL = 12

private val KNOWN_MIGRATIONS =
    KnownMigrations(
        app = GeneratedMigrations.app.map { it.id },
        workspace = GeneratedMigrations.workspace.map { it.id },
    )

private val outputJson =
    Json {
        explicitNulls = true
        encodeDefaults = true
    }

/** What a call answered, in the shape the scenario files record it. */
data class Answer(val ok: Boolean, val output: JsonElement?, val code: String?, val message: String?)

private val pages = ScriptedPages()

/**
 * Replays the calls the TypeScript core recorded (the files of `fixtures/parity/study`) against the multiplatform core
 * over a copy of the frozen workspace, moving the clock and the time zone like the scenario did.
 */
@Suppress("TooManyFunctions")
class ScenarioReplay(
    val dir: File,
    private val workspaceFolder: String,
    http: com.luk3rr.mind.core.settings.HttpFetch = com.luk3rr.mind.core.settings.HttpFetch.None,
    llmBaseUrl: String = com.luk3rr.mind.core.settings.OPENROUTER_URL,
    model: com.luk3rr.mind.core.llm.LlmProvider? = null,
    appVersion: String = "0.0.0",
    links: com.luk3rr.mind.core.LinkOpener? = null,
) {
    internal var nowMs = 0L
    private var tz = 0
    private var issued = 0
    internal val core =
        DefaultCoreApi(
            BundledStoreFactory(environment = emptyMap()),
            dir.absolutePath,
            KNOWN_MIGRATIONS,
            { tz },
            normalizer = platformNormalizer,
            formats = importFormats(),
            // The scenarios were recorded without an OCR engine.
            extractor = desktopReader(ocr = null),
            webPages = pages,
            http = http,
            appVersion = appVersion,
            links = links,
            llmBaseUrl = llmBaseUrl,
            model = model,
            ids = IdSource { "00000000-0000-4000-8000-" + (++issued).toString().padStart(UUID_TAIL, '0') },
        ) { nowMs }

    /** Opens the workspace and claims the folder, as the person does the first time. */
    suspend fun start() {
        File(dir, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
        check(core.openWorkspace(1) is Result.Ok) { "the workspace does not open" }
    }

    fun close() = core.close()

    /** The channels this unit of the app implements; a step on another one is skipped by the caller. */
    fun implements(channel: String): Boolean = channel in IMPLEMENTED

    suspend fun run(step: JsonObject): Answer {
        nowMs = Instant.parse(step.getValue("at").jsonPrimitive.content).toEpochMilli()
        tz = step.getValue("tzOffset").jsonPrimitive.content.toInt()
        val input = step.getValue("input").jsonObject
        val channel = step.getValue("channel").jsonPrimitive.content
        return importChannel(channel, input, step) ?: jobChannel(channel, input) ?: studyChannel(channel, input)
            ?: timeChannel(channel, input)
            ?: statsChannel(channel, input)
            ?: practiceChannel(channel, input) ?: examChannel(channel, input) ?: manageChannel(channel, input)
            ?: libraryChannel(channel, input) ?: reviewChannel(channel, input)
            ?: authoringChannel(channel, input) ?: settingsChannel(channel, input) ?: assistChannel(channel, input)

            ?: error("not implemented yet: $channel")
    }

    private suspend fun studyChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "study:today" -> call(StudyTodayInput.serializer(), TodayStudy.serializer(), input) { core.study.today(it) }

        "study:next" -> call(StudyNextInput.serializer(), StudyNextOutput.serializer(), input) {
            core.study.next(it)
        }

        "today:summary" ->
            call(WorkspaceOnlyInput.serializer(), TodaySummary.serializer(), input) { core.study.summary(it) }

        "study:rate" -> call(StudyRateInput.serializer(), EmptyOutput.serializer(), input) { core.study.rate(it) }

        "study:undo" -> call(WorkspaceOnlyInput.serializer(), StudyUndoOutput.serializer(), input) {
            core.study.undo(it)
        }

        "study:saveSettings" ->
            call(StudySaveSettingsInput.serializer(), StudySettingsInfo.serializer(), input) {
                core.study.saveSettings(it)
            }

        else -> null
    }

    private suspend fun practiceChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "practice:next" ->
            call(PracticeNextInput.serializer(), PracticeNextOutput.serializer(), input) { core.practice.next(it) }

        "practice:answer" ->
            call(PracticeAnswerInput.serializer(), PracticeAnswerOutput.serializer(), input) {
                core.practice.answer(it)
            }

        "practice:counts" ->
            call(PracticeCountsInput.serializer(), PracticeCounts.serializer(), input) { core.practice.counts(it) }

        "practice:facets" ->
            call(WorkspaceOnlyInput.serializer(), StudyFacets.serializer(), input) { core.practice.facets(it) }

        "practice:settings" ->
            call(WorkspaceOnlyInput.serializer(), PracticeSettingsPair.serializer(), input) {
                core.practice.settings(it)
            }

        "practice:saveSettings" ->
            call(PracticeSaveSettingsInput.serializer(), PracticeSettingsInfo.serializer(), input) {
                core.practice.saveSettings(it)
            }

        "practice:pendingCount" ->
            call(WorkspaceOnlyInput.serializer(), PendingCount.serializer(), input) { core.practice.pendingCount(it) }

        "practice:openFeedback" ->
            call(OpenFeedbackInput.serializer(), OpenFeedbackOutput.serializer(), input) {
                core.practice.openFeedback(it)
            }

        "practice:releaseBlock" ->
            call(ReleaseBlockInput.serializer(), ReleaseBlockOutput.serializer(), input) {
                core.practice.releaseBlock(it)
            }

        "practice:releaseAbandoned" ->
            call(WorkspaceOnlyInput.serializer(), ReleasedCount.serializer(), input) {
                core.practice.releaseAbandoned(it)
            }

        else -> null
    }

    private suspend fun manageChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "topics:list" -> call(WorkspaceOnlyInput.serializer(), TopicList.serializer(), input) { core.topics.list(it) }

        "topics:rename" ->
            call(TopicRenameInput.serializer(), TopicInfo.serializer(), input) { core.topics.rename(it) }

        "topics:merge" -> call(TopicMergeInput.serializer(), TopicInfo.serializer(), input) { core.topics.merge(it) }

        "topics:delete" ->
            call(TopicDeleteInput.serializer(), EmptyOutput.serializer(), input) { core.topics.delete(it) }

        "workspace:list" ->
            call(WorkspaceListInput.serializer(), WorkspaceList.serializer(), input) { core.listWorkspaces() }

        "workspace:create" ->
            call(WorkspaceCreateInput.serializer(), WorkspaceInfo.serializer(), input) { core.workspaces.create(it) }

        "workspace:rename" ->
            call(WorkspaceRenameInput.serializer(), WorkspaceInfo.serializer(), input) { core.workspaces.rename(it) }

        "workspace:delete" ->
            call(WorkspaceDeleteInput.serializer(), EmptyOutput.serializer(), input) { core.workspaces.delete(it) }

        else -> null
    }

    private suspend fun libraryChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "material:list" ->
            call(WorkspaceOnlyInput.serializer(), MaterialList.serializer(), input) { core.library.list(it) }

        "material:rename" ->
            call(MaterialRenameInput.serializer(), MaterialView.serializer(), input) { core.library.rename(it) }

        "material:setSubject" ->
            call(MaterialSubjectInput.serializer(), MaterialView.serializer(), input) { core.library.setSubject(it) }

        "material:setChunkLabel" ->
            call(ChunkLabelInput.serializer(), ChunkInfo.serializer(), input) { core.library.setChunkLabel(it) }

        "material:delete" ->
            call(MaterialIdInput.serializer(), EmptyOutput.serializer(), input) { core.library.delete(it) }

        "material:chunks" ->
            call(ChunksInput.serializer(), ChunkPage.serializer(), input) { core.library.chunks(it) }

        "material:search" ->
            call(SearchInput.serializer(), SearchOutput.serializer(), input) { core.library.search(it) }

        else -> null
    }

    private suspend fun settingsChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "settings:get" -> call(EmptyOutput.serializer(), SettingsView.serializer(), input) { core.settings.get() }

        "settings:save" ->
            call(SettingsSaveInput.serializer(), EmptyOutput.serializer(), input) { core.settings.save(it) }

        "settings:clearKey" ->
            call(EmptyOutput.serializer(), EmptyOutput.serializer(), input) { core.settings.clearKey() }

        "settings:setConsent" ->
            call(SetConsentInput.serializer(), EmptyOutput.serializer(), input) { core.settings.setConsent(it) }

        "settings:getCost" ->
            call(CostInput.serializer(), CostOutput.serializer(), input) { core.settings.getCost(it) }

        else -> null
    }

    /** `material:import` with the files the scenario handed over; the answer comes once they have been read. */
    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun importChannel(channel: String, input: JsonObject, step: JsonObject): Answer? = when (channel) {
        "material:import" -> importFiles(input, step.getValue("files").jsonArray)
        "material:importUrl" -> importUrl(input, step["pages"]?.jsonObject)
        else -> null
    }

    private suspend fun importUrl(input: JsonObject, served: JsonObject?): Answer {
        pages.served = served ?: JsonObject(emptyMap())
        val workspaceId = input.getValue("workspaceId").jsonPrimitive.content.toInt()
        val result = core.materials.importUrl(workspaceId, input.getValue("url").jsonPrimitive.content)
        core.materials.awaitJobs()
        return when (result) {
            is Result.Ok ->
                Answer(true, outputJson.encodeToJsonElement(MaterialView.serializer(), result.data), null, null)

            is Result.Fail -> Answer(false, null, result.error.code.name, result.error.message)
        }
    }

    private suspend fun importFiles(input: JsonObject, files: JsonArray): Answer {
        val picked = files.map {
            val file = it.jsonObject
            MaterialFile(
                file.getValue("name").jsonPrimitive.content,
                Base64.decode(file.getValue("base64").jsonPrimitive.content),
            )
        }
        val workspaceId = input.getValue("workspaceId").jsonPrimitive.content.toInt()
        val result = core.materials.importFiles(workspaceId, picked)
        core.materials.awaitJobs()
        return when (result) {
            is Result.Ok ->
                Answer(true, outputJson.encodeToJsonElement(MaterialImportOutput.serializer(), result.data), null, null)

            is Result.Fail -> Answer(false, null, result.error.code.name, result.error.message)
        }
    }

    /** `material:analyze`, answered once the analysis it queued has ended. */
    private suspend fun jobChannel(channel: String, input: JsonObject): Answer? = if (channel !=
        "material:analyze"
    ) {
        null
    } else {
        call(MaterialIdInput.serializer(), AnalyzeOutput.serializer(), input) { core.materials.analyze(it) }
            .also { core.materials.awaitJobs() }
    }

    /** The generation channels; a generation that starts is answered once its job has ended. */
    private suspend fun generationChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "generation:estimate",
        ->
            call(GenerationRequest.serializer(), GenerationEstimate.serializer(), input) {
                core.generation.estimate(it)
            }

        "generation:start" ->
            call(GenerationRequest.serializer(), RunView.serializer(), input) { core.generation.start(it) }
                .also { core.materials.awaitJobs() }

        "generation:get" ->
            call(GenerationRunInput.serializer(), RunView.serializer(), input) { core.generation.get(it) }

        "generation:cancel" ->
            call(GenerationRunInput.serializer(), CancelOutput.serializer(), input) { core.generation.cancel(it) }

        else -> chatChannel(channel, input)
    }

    private suspend fun chatChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "chat:history" ->
            call(WorkspaceOnlyInput.serializer(), ChatHistory.serializer(), input) { core.chat.history(it) }

        "chat:ask" -> call(ChatAskInput.serializer(), ChatReply.serializer(), input) { core.chat.ask(it) }

        "chat:clear" -> call(WorkspaceOnlyInput.serializer(), ChatCleared.serializer(), input) { core.chat.clear(it) }

        else -> selectionChannel(channel, input)
    }

    private suspend fun selectionChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "selection:estimate" -> call(SelectionRequest.serializer(), SelectionEstimate.serializer(), input) {
            core.selection.estimate(it)
        }

        "selection:generate" -> call(SelectionRequest.serializer(), SelectionResult.serializer(), input) {
            core.selection.generate(it)
        }

        else -> updateChannel(channel, input)
    }

    private suspend fun updateChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "update:state" -> call(WorkspaceListInput.serializer(), UpdateState.serializer(), input) {
            core.updates.state()
        }

        // The channel is what the person asks for, so it looks even when the notice is off.
        "update:check" -> call(WorkspaceListInput.serializer(), UpdateCheck.serializer(), input) {
            core.updates.check(true)
        }

        "update:setEnabled" -> call(UpdateEnabledInput.serializer(), UpdateState.serializer(), input) {
            core.updates.setEnabled(it)
        }

        "update:dismiss" -> call(UpdateDismissInput.serializer(), UpdateState.serializer(), input) {
            core.updates.dismiss(it)
        }

        "update:openRelease" -> call(WorkspaceListInput.serializer(), EmptyOutput.serializer(), input) {
            core.updates.openRelease()
        }

        else -> null
    }

    private suspend fun assistChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "assist:improve" ->
            call(AssistInput.serializer(), AssistProposal.serializer(), input) { core.assist.improve(it) }

        else -> generationChannel(channel, input)
    }

    private suspend fun authoringChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "image:get" -> call(ImageGetInput.serializer(), ImageData.serializer(), input) { core.images.get(it) }

        "image:stats" ->
            call(WorkspaceOnlyInput.serializer(), ImageStats.serializer(), input) { core.images.stats(it) }

        "image:sweep" ->
            call(ImageSweepInput.serializer(), ImageSweepOutput.serializer(), input) { core.images.sweep(it) }

        "items:create" ->
            call(CreateItemInput.serializer(), CreatedItem.serializer(), input) { core.authoring.create(it) }

        "source:resolve" ->
            call(ResolveSourceInput.serializer(), ResolvedSource.serializer(), input) {
                core.authoring.resolveSource(it)
            }

        else -> null
    }

    private suspend fun reviewChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "generation:list" ->
            call(WorkspaceOnlyInput.serializer(), RunList.serializer(), input) { core.review.generations(it) }

        "review:list" -> call(ReviewListInput.serializer(), ReviewList.serializer(), input) { core.review.list(it) }

        "review:get" -> call(ReviewItemInput.serializer(), ReviewDetail.serializer(), input) { core.review.get(it) }

        "review:approve" ->
            call(ReviewIdsInput.serializer(), ReviewResult.serializer(), input) { core.review.approve(it) }

        "review:discard" ->
            call(ReviewIdsInput.serializer(), ReviewResult.serializer(), input) { core.review.discard(it) }

        "review:approveAll" ->
            call(ReviewRunInput.serializer(), ReviewResult.serializer(), input) { core.review.approveAll(it) }

        "review:edit" -> call(ReviewEditInput.serializer(), ReviewItem.serializer(), input) { core.review.edit(it) }

        "review:discardApproved" ->
            call(ReviewItemInput.serializer(), DiscardedFlag.serializer(), input) { core.review.discardApproved(it) }

        "review:restore" ->
            call(ReviewItemInput.serializer(), RestoredStatus.serializer(), input) { core.review.restore(it) }

        "items:bulk" -> call(BulkInput.serializer(), BulkResult.serializer(), input) { core.review.bulk(it) }

        else -> null
    }

    private suspend fun examChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "pretest:start" ->
            call(PretestStartInput.serializer(), PretestRound.serializer(), input) { core.pretest.start(it) }

        "pretest:answer" ->
            call(PretestAnswerInput.serializer(), EmptyOutput.serializer(), input) { core.pretest.answer(it) }

        "pretest:summary" ->
            call(PretestSummaryInput.serializer(), PretestSummary.serializer(), input) { core.pretest.summary(it) }

        "pretest:history" ->
            call(PretestHistoryInput.serializer(), PretestHistory.serializer(), input) { core.pretest.history(it) }

        "errors:list" -> call(ErrorsListInput.serializer(), ErrorsList.serializer(), input) { core.notebook.list(it) }

        "errors:makeCard" ->
            call(MakeCardInput.serializer(), CardCreated.serializer(), input) { core.notebook.makeCard(it) }

        else -> null
    }

    private suspend fun statsChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "stats:overview" ->
            call(WorkspaceOnlyInput.serializer(), StatsOverview.serializer(), input) { core.stats.overview(it) }

        "stats:calibration" ->
            call(StatsCalibrationInput.serializer(), Calibration.serializer(), input) { core.stats.calibration(it) }

        "stats:materials" ->
            call(WorkspaceOnlyInput.serializer(), MaterialStats.serializer(), input) { core.stats.materials(it) }

        else -> null
    }

    private suspend fun timeChannel(channel: String, input: JsonObject): Answer? = when (channel) {
        "time:state" -> timeCall(input) { core.time.state(it) }

        "time:start" -> call(TimeStartInput.serializer(), TimeState.serializer(), input) { core.time.start(it) }

        "time:pause" -> timeCall(input) { core.time.pause(it) }

        "time:resume" -> timeCall(input) { core.time.resume(it) }

        "time:stop" -> timeCall(input) { core.time.stop(it) }

        "time:activity" ->
            call(TimeActivityInput.serializer(), EmptyOutput.serializer(), input) { core.time.activity(it) }

        "time:blur" -> call(WorkspaceOnlyInput.serializer(), EmptyOutput.serializer(), input) { core.time.blur(it) }

        "time:getSettings" ->
            call(WorkspaceOnlyInput.serializer(), TimeSettings.serializer(), input) { core.timeReport.settings(it) }

        "time:saveSettings" ->
            call(TimeSaveSettingsInput.serializer(), TimeSettings.serializer(), input) {
                core.timeReport.saveSettings(it)
            }

        "time:stats" ->
            call(TimeStatsInput.serializer(), TimeStats.serializer(), input) { core.timeReport.stats(it) }

        "time:sessions" ->
            call(TimeSessionsInput.serializer(), SessionList.serializer(), input) { core.timeReport.sessions(it) }

        "time:deleteSession" ->
            call(TimeDeleteSessionInput.serializer(), EmptyOutput.serializer(), input) {
                core.timeReport.deleteSession(it)
            }

        else -> null
    }

    private suspend fun timeCall(input: JsonObject, use: suspend (WorkspaceOnlyInput) -> Result<TimeState>) =
        call(WorkspaceOnlyInput.serializer(), TimeState.serializer(), input, use)

    private suspend fun <I, O> call(
        inSerializer: KSerializer<I>,
        outSerializer: KSerializer<O>,
        input: JsonObject,
        use: suspend (I) -> Result<O>,
    ): Answer {
        val decoded = Contract.decode(inSerializer, input.toString())
        val result = if (decoded is Result.Ok) use(decoded.data) else decoded as Result.Fail
        return when (result) {
            is Result.Ok -> Answer(true, outputJson.encodeToJsonElement(outSerializer, result.data), null, null)
            is Result.Fail -> Answer(false, null, result.error.code.name, result.error.message)
        }
    }

    /** The rows a step recorded, read again from the database file the replay wrote. */
    fun rows(shape: JsonElement): JsonElement = ReplayRows.read(dir, workspaceFolder, shape)

    private companion object {
        val IMPLEMENTED =
            setOf("study:rate", "study:undo", "study:saveSettings", "study:today", "study:next", "today:summary") +
                setOf(
                    "time:state", "time:start", "time:pause", "time:resume", "time:stop", "time:activity", "time:blur",
                    "time:getSettings", "time:saveSettings", "time:stats", "time:sessions", "time:deleteSession",
                    "stats:overview", "stats:calibration", "stats:materials",
                ) +
                setOf(
                    "practice:next", "practice:answer", "practice:counts", "practice:facets", "practice:settings",
                    "practice:saveSettings", "practice:pendingCount", "practice:openFeedback",
                    "practice:releaseBlock", "practice:releaseAbandoned",
                ) +
                setOf("assist:improve", "material:import", "material:importUrl", "material:analyze") +
                setOf("generation:estimate", "generation:start", "generation:get", "generation:cancel") +
                setOf("chat:history", "chat:ask", "chat:clear", "selection:estimate", "selection:generate") +
                setOf(
                    "pretest:start",
                    "pretest:answer",
                    "pretest:summary",
                    "pretest:history",
                    "errors:list",
                    "errors:makeCard",
                    "topics:list",
                    "topics:rename",
                    "topics:merge",
                    "topics:delete",
                    "workspace:list",
                    "workspace:create",
                    "workspace:rename",
                    "workspace:delete",
                ) +
                setOf(
                    "material:list",
                    "material:rename",
                    "material:setSubject",
                    "material:setChunkLabel",
                    "material:delete",
                    "material:chunks",
                    "material:search",
                ) +
                setOf(
                    "items:create", "source:resolve", "image:get", "image:stats", "image:sweep",
                    "settings:get", "settings:save", "settings:clearKey", "settings:setConsent", "settings:getCost",
                    "generation:list", "review:list", "review:get", "review:approve", "review:discard",
                    "review:approveAll",
                    "review:edit", "review:discardApproved", "review:restore", "items:bulk",
                ) +
                setOf("update:state", "update:check", "update:setEnabled", "update:dismiss", "update:openRelease")
    }
}
