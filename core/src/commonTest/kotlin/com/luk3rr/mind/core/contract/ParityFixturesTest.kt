/*
 * Filename: ParityFixturesTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.contract

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private const val EXPECTED_ERROR_CODES = 31

private class Channel(val file: String, val input: DeserializationStrategy<*>, val output: DeserializationStrategy<*>)

/** Checks the DTOs against the frozen payloads recorded as the reference. */
class ParityFixturesTest {
    private val channels =
        listOf(
            Channel("workspace-list", WorkspaceListInput.serializer(), WorkspaceList.serializer()),
            Channel("items-list", ItemsListInput.serializer(), ItemList.serializer()),
            Channel("study-next", StudyNextInput.serializer(), StudyNextOutput.serializer()),
            Channel("study-today", StudyTodayInput.serializer(), TodayStudy.serializer()),
            Channel("study-rate", StudyRateInput.serializer(), EmptyOutput.serializer()),
            Channel("study-undo", WorkspaceOnlyInput.serializer(), StudyUndoOutput.serializer()),
            Channel("study-saveSettings", StudySaveSettingsInput.serializer(), StudySettingsInfo.serializer()),
            Channel("today-summary", WorkspaceOnlyInput.serializer(), TodaySummary.serializer()),
            Channel("time-state", WorkspaceOnlyInput.serializer(), TimeState.serializer()),
            Channel("time-start", TimeStartInput.serializer(), TimeState.serializer()),
            Channel("time-pause", WorkspaceOnlyInput.serializer(), TimeState.serializer()),
            Channel("time-resume", WorkspaceOnlyInput.serializer(), TimeState.serializer()),
            Channel("time-stop", WorkspaceOnlyInput.serializer(), TimeState.serializer()),
            Channel("time-activity", TimeActivityInput.serializer(), EmptyOutput.serializer()),
            Channel("time-blur", WorkspaceOnlyInput.serializer(), EmptyOutput.serializer()),
            Channel("time-getSettings", WorkspaceOnlyInput.serializer(), TimeSettings.serializer()),
            Channel("time-saveSettings", TimeSaveSettingsInput.serializer(), TimeSettings.serializer()),
            Channel("time-stats", TimeStatsInput.serializer(), TimeStats.serializer()),
            Channel("time-sessions", TimeSessionsInput.serializer(), SessionList.serializer()),
            Channel("time-deleteSession", TimeDeleteSessionInput.serializer(), EmptyOutput.serializer()),
            Channel("stats-overview", WorkspaceOnlyInput.serializer(), StatsOverview.serializer()),
            Channel("stats-calibration", StatsCalibrationInput.serializer(), Calibration.serializer()),
            Channel("stats-materials", WorkspaceOnlyInput.serializer(), MaterialStats.serializer()),
            Channel("practice-next", PracticeNextInput.serializer(), PracticeNextOutput.serializer()),
            Channel("practice-answer", PracticeAnswerInput.serializer(), PracticeAnswerOutput.serializer()),
            Channel("practice-counts", PracticeCountsInput.serializer(), PracticeCounts.serializer()),
            Channel("practice-facets", WorkspaceOnlyInput.serializer(), StudyFacets.serializer()),
            Channel("practice-settings", WorkspaceOnlyInput.serializer(), PracticeSettingsPair.serializer()),
            Channel(
                "practice-saveSettings",
                PracticeSaveSettingsInput.serializer(),
                PracticeSettingsInfo.serializer(),
            ),
            Channel("practice-pendingCount", WorkspaceOnlyInput.serializer(), PendingCount.serializer()),
            Channel("practice-openFeedback", OpenFeedbackInput.serializer(), OpenFeedbackOutput.serializer()),
            Channel("practice-releaseBlock", ReleaseBlockInput.serializer(), ReleaseBlockOutput.serializer()),
            Channel("practice-releaseAbandoned", WorkspaceOnlyInput.serializer(), ReleasedCount.serializer()),
            Channel("pretest-start", PretestStartInput.serializer(), PretestRound.serializer()),
            Channel("pretest-answer", PretestAnswerInput.serializer(), EmptyOutput.serializer()),
            Channel("pretest-summary", PretestSummaryInput.serializer(), PretestSummary.serializer()),
            Channel("pretest-history", PretestHistoryInput.serializer(), PretestHistory.serializer()),
            Channel("errors-list", ErrorsListInput.serializer(), ErrorsList.serializer()),
            Channel("errors-makeCard", MakeCardInput.serializer(), CardCreated.serializer()),
            Channel("topics-list", WorkspaceOnlyInput.serializer(), TopicList.serializer()),
            Channel("topics-rename", TopicRenameInput.serializer(), TopicInfo.serializer()),
            Channel("topics-merge", TopicMergeInput.serializer(), TopicInfo.serializer()),
            Channel("topics-delete", TopicDeleteInput.serializer(), EmptyOutput.serializer()),
            Channel("workspace-create", WorkspaceCreateInput.serializer(), WorkspaceInfo.serializer()),
            Channel("workspace-rename", WorkspaceRenameInput.serializer(), WorkspaceInfo.serializer()),
            Channel("workspace-delete", WorkspaceDeleteInput.serializer(), EmptyOutput.serializer()),
            Channel("material-list", WorkspaceOnlyInput.serializer(), MaterialList.serializer()),
            Channel("material-rename", MaterialRenameInput.serializer(), MaterialView.serializer()),
            Channel("material-setSubject", MaterialSubjectInput.serializer(), MaterialView.serializer()),
            Channel("material-setChunkLabel", ChunkLabelInput.serializer(), ChunkInfo.serializer()),
            Channel("material-delete", MaterialIdInput.serializer(), EmptyOutput.serializer()),
            Channel("material-chunks", ChunksInput.serializer(), ChunkPage.serializer()),
            Channel("material-search", SearchInput.serializer(), SearchOutput.serializer()),
            Channel("image-stats", WorkspaceOnlyInput.serializer(), ImageStats.serializer()),
            Channel("image-sweep", ImageSweepInput.serializer(), ImageSweepOutput.serializer()),
            Channel("image-get", ImageGetInput.serializer(), ImageData.serializer()),
            Channel("items-create", CreateItemInput.serializer(), CreatedItem.serializer()),
            Channel("source-resolve", ResolveSourceInput.serializer(), ResolvedSource.serializer()),
            Channel("generation-list", WorkspaceOnlyInput.serializer(), RunList.serializer()),
            Channel("review-list", ReviewListInput.serializer(), ReviewList.serializer()),
            Channel("review-get", ReviewItemInput.serializer(), ReviewDetail.serializer()),
            Channel("review-approve", ReviewIdsInput.serializer(), ReviewResult.serializer()),
            Channel("review-discard", ReviewIdsInput.serializer(), ReviewResult.serializer()),
            Channel("review-approveAll", ReviewRunInput.serializer(), ReviewResult.serializer()),
            Channel("review-edit", ReviewEditInput.serializer(), ReviewItem.serializer()),
            Channel("review-discardApproved", ReviewItemInput.serializer(), DiscardedFlag.serializer()),
            Channel("review-restore", ReviewItemInput.serializer(), RestoredStatus.serializer()),
            Channel("items-bulk", BulkInput.serializer(), BulkResult.serializer()),
        )

    private fun resource(path: String): String = readFixture(path)

    private fun json(path: String): JsonObject = Json.parseToJsonElement(resource(path)).jsonObject

    private fun cases(side: JsonObject, key: String): JsonArray = side.getValue(key).jsonArray

    private fun payload(case: JsonElement): String = case.jsonObject.getValue("payload").toString()

    private fun check(channel: Channel, name: String, strategy: DeserializationStrategy<*>) {
        val side = json("contract/${channel.file}.json").getValue(name).jsonObject
        for (case in cases(side, "valid")) {
            val result = Contract.decode(strategy, payload(case))
            val id =
                case.jsonObject
                    .getValue("id")
                    .jsonPrimitive.content
            assertIs<Result.Ok<*>>(result, "${channel.file} $name $id should be accepted: $result")
        }
        for (case in cases(side, "invalid")) {
            val result = Contract.decode(strategy, payload(case))
            val id =
                case.jsonObject
                    .getValue("id")
                    .jsonPrimitive.content
            val failure =
                assertIs<Result.Fail>(result, "${channel.file} $name $id should be refused")
            assertEquals(ErrorCode.VALIDATION_ERROR, failure.error.code)
            assertEquals(
                case.jsonObject
                    .getValue("code")
                    .jsonPrimitive.content,
                failure.error.code.name,
            )
        }
    }

    @Test
    fun inputsMatchTheFrozenPayloads() {
        channels.forEach { check(it, "input", it.input) }
    }

    @Test
    fun outputsMatchTheFrozenPayloads() {
        channels.forEach { check(it, "output", it.output) }
    }

    @Test
    fun errorCodesCoverTheRecordedList() {
        val expected =
            json("contract/errors.json")
                .getValue("codes")
                .jsonArray
                .map { it.jsonPrimitive.content }
        assertEquals(expected, ErrorCode.entries.map { it.name })
        assertEquals(EXPECTED_ERROR_CODES, ErrorCode.entries.size)
    }

    @Test
    fun contractVersionMatchesTheFixtures() {
        val version = json("contract/errors.json").getValue("contractVersion").jsonPrimitive.content
        assertEquals(Contract.VERSION.toString(), version)
    }

    @Test
    fun aDecodedGoldenCardKeepsItsPreviews() {
        val side = json("contract/study-next.json").getValue("output").jsonObject
        val first = cases(side, "valid").first()
        val result = Contract.decode(StudyNextOutput.serializer(), payload(first))
        val output = assertIs<Result.Ok<StudyNextOutput>>(result).data
        val card = checkNotNull(output.card)
        assertEquals("1 min", card.previews.again)
    }

    @Test
    fun everyChannelOfPracticeNotebookTopicsAndWorkspacesIsChecked() {
        val files = channels.map { it.file }.toSet()
        val expected =
            listOf(
                "practice-next", "practice-answer", "practice-counts", "practice-facets", "practice-settings",
                "practice-saveSettings", "practice-pendingCount", "practice-openFeedback", "practice-releaseBlock",
                "practice-releaseAbandoned", "pretest-start", "pretest-answer", "pretest-summary", "pretest-history",
                "errors-list", "errors-makeCard", "topics-list", "topics-rename", "topics-merge", "topics-delete",
                "workspace-create", "workspace-rename", "workspace-delete",
            )
        assertEquals(expected.toSet(), files.intersect(expected.toSet()))
    }

    @Test
    fun everyChannelOfTheLibraryIsChecked() {
        val files = channels.map { it.file }.toSet()
        val expected =
            listOf(
                "material-list",
                "material-rename",
                "material-setSubject",
                "material-setChunkLabel",
                "material-delete",
                "material-chunks",
                "material-search",
            )
        assertEquals(expected.toSet(), files.intersect(expected.toSet()))
    }

    @Test
    fun everyChannelOfTheReviewIsChecked() {
        val files = channels.map { it.file }.toSet()
        val expected =
            listOf(
                "items-create", "source-resolve", "image-get", "image-stats", "image-sweep",
                "generation-list", "review-list", "review-get", "review-approve", "review-discard",
                "review-approveAll", "review-edit",
                "review-discardApproved", "review-restore", "items-bulk",
            )
        assertEquals(expected.toSet(), files.intersect(expected.toSet()))
    }

    @Test
    fun everyCaseOfEveryChannelOfTheStudyLoopIsChecked() {
        val files = channels.map { it.file }.toSet()
        val expected =
            listOf(
                "study-next", "study-today", "study-rate", "study-undo", "study-saveSettings", "today-summary",
                "time-state", "time-start", "time-pause", "time-resume", "time-stop", "time-activity", "time-blur",
                "time-getSettings", "time-saveSettings", "time-stats", "time-sessions", "time-deleteSession",
                "stats-overview", "stats-calibration", "stats-materials",
            )
        assertEquals(expected.toSet(), files.intersect(expected.toSet()))
    }

    @Test
    fun aDecodedTodayKeepsTheCountsAndTheDefaults() {
        val side = json("contract/study-today.json").getValue("output").jsonObject
        val output = assertIs<Result.Ok<TodayStudy>>(
            Contract.decode(TodayStudy.serializer(), payload(cases(side, "valid").first())),
        ).data
        assertEquals(output.counts.toStudy, output.counts.learning + output.counts.review + output.counts.newAvailable)
        assertEquals(20, output.defaults.newPerDay)
    }
}
