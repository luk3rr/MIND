/*
 * Filename: StudyTabTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.StatsApi
import com.luk3rr.mind.core.StudyApi
import com.luk3rr.mind.core.TimeApi
import com.luk3rr.mind.core.TimeReportApi
import com.luk3rr.mind.core.WorkspaceSession
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.contract.ItemList
import com.luk3rr.mind.core.contract.Piece
import com.luk3rr.mind.core.contract.Previews
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StatsCalibrationInput
import com.luk3rr.mind.core.contract.StudyNextInput
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudySaveSettingsInput
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeDeleteSessionInput
import com.luk3rr.mind.core.contract.TimeEditSessionInput
import com.luk3rr.mind.core.contract.TimeLeaveInput
import com.luk3rr.mind.core.contract.TimeSaveSettingsInput
import com.luk3rr.mind.core.contract.TimeSessionsInput
import com.luk3rr.mind.core.contract.TimeStartInput
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStatsInput
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceList
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.WRITER_ACTIVE
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.core.study.ReviewOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.test.Test

/** The study channels are not used by these tests. */
private object NoStudy : StudyApi {
    private val unused = fail(ErrorCode.INTERNAL_ERROR, "not used")

    override suspend fun today(input: StudyTodayInput) = unused

    override suspend fun next(input: StudyNextInput) = unused

    override suspend fun rate(input: StudyRateInput) = unused

    override suspend fun undo(input: WorkspaceOnlyInput) = unused

    override suspend fun saveSettings(input: StudySaveSettingsInput) = unused

    override suspend fun summary(input: WorkspaceOnlyInput) = unused
}

/** The timer is not used by these tests. */
@Suppress("TooManyFunctions") // one function per operation of the timer
private object NoTime : TimeApi {
    private val unused = fail(ErrorCode.INTERNAL_ERROR, "not used")

    override val changes: Flow<TimeState> = emptyFlow()

    override suspend fun state(input: WorkspaceOnlyInput) = unused

    override suspend fun start(input: TimeStartInput) = unused

    override suspend fun pause(input: WorkspaceOnlyInput) = unused

    override suspend fun resume(input: WorkspaceOnlyInput) = unused

    override suspend fun stop(input: WorkspaceOnlyInput) = unused

    override suspend fun activity(input: TimeActivityInput) = unused

    override suspend fun leave(input: TimeLeaveInput) = unused

    override suspend fun blur() = unused

    override suspend fun tick() = unused

    override suspend fun acceptMissed(input: WorkspaceOnlyInput) = unused

    override suspend fun dismissMissed(input: WorkspaceOnlyInput) = unused

    override suspend fun shutdown(input: WorkspaceOnlyInput) = unused
}

private object NoTimeReport : TimeReportApi {
    private val unused = fail(ErrorCode.INTERNAL_ERROR, "not used")

    override suspend fun settings(input: WorkspaceOnlyInput) = unused

    override suspend fun saveSettings(input: TimeSaveSettingsInput) = unused

    override suspend fun stats(input: TimeStatsInput) = unused

    override suspend fun sessions(input: TimeSessionsInput) = unused

    override suspend fun deleteSession(input: TimeDeleteSessionInput) = unused

    override suspend fun editSession(input: TimeEditSessionInput) = unused
}

/** The statistics are not used by these tests. */
private object NoStats : StatsApi {
    private val unused = fail(ErrorCode.INTERNAL_ERROR, "not used")

    override suspend fun overview(input: WorkspaceOnlyInput) = unused

    override suspend fun calibration(input: StatsCalibrationInput) = unused

    override suspend fun materials(input: WorkspaceOnlyInput) = unused
}

private class FakeCore(private val warnings: List<String> = emptyList()) : CoreApi {
    override val study: StudyApi = NoStudy

    override val time: TimeApi = NoTime

    override val timeReport: TimeReportApi = NoTimeReport

    override val stats: StatsApi = NoStats

    override val practice: com.luk3rr.mind.core.PracticeApi = NoPractice

    override val pretest: com.luk3rr.mind.core.PretestApi = NoPretest

    override val notebook: com.luk3rr.mind.core.NotebookApi = NoNotebook

    override val topics: com.luk3rr.mind.core.TopicsApi = NoTopics

    override val workspaces: com.luk3rr.mind.core.WorkspacesApi = ScriptedWorkspaces()

    override val library: com.luk3rr.mind.core.LibraryApi get() = error("not used")

    override val tags: com.luk3rr.mind.core.MaterialTagApi get() = error("not used")

    override val review: com.luk3rr.mind.core.ReviewApi get() = error("not used")

    override val authoring: com.luk3rr.mind.core.AuthoringApi get() = error("not used")

    override val images: com.luk3rr.mind.core.ImageApi get() = error("not used")

    override val imports: com.luk3rr.mind.core.ImportApi get() = error("not used")

    override val backup: com.luk3rr.mind.core.BackupApi get() = error("not used")

    override val settings: com.luk3rr.mind.core.SettingsApi get() = error("not used")

    override val assist: com.luk3rr.mind.core.AssistApi get() = error("not used")

    private val workspace = WorkspaceInfo(1, "Sample workspace", "2026-03-10T15:00:00.000Z")
    private val item =
        ItemInfo(
            1, "card", "qa", "What is ATP?", "Energy", "approved", null, "Biology", null, null,
            false, "x", "generated", "Notes", 1, false,
        )

    override suspend fun listWorkspaces() = Result.Ok(WorkspaceList(listOf(workspace)))

    override suspend fun openWorkspace(workspaceId: Int) =
        Result.Ok(WorkspaceSession(workspaceId, workspace.name, true), warnings)

    override suspend fun claimDataFolder(workspaceId: Int) =
        Result.Ok(WorkspaceSession(workspaceId, workspace.name, false))

    override suspend fun listItems(workspaceId: Int) = Result.Ok(ItemList(listOf(item)))

    override suspend fun cardView(workspaceId: Int, itemId: Int) = Result.Ok(
        CardView(
            itemId, "qa", "Biology", "Notes", 1, null, true,
            listOf(Piece("What is ATP?", false)), listOf(Piece("Energy currency", false)), null,
            Previews("1 min", "6 min", "10 min", "4 d"),
        ),
    )

    override suspend fun previewReview(workspaceId: Int, itemId: Int, rating: Rating) =
        Result.Ok(ReviewOutcome("2026-03-10T15:10:00.000Z", 1, 1, 0))
}

class StudyTabTest {
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun walksFromTheFolderToTheCardAndShowsThePreviewOfARating() = runComposeUiTest {
        setContent { App(AppTab.STUDY, { FakeCore() }, "/data") }
        onNodeWithText("Abrir").performClick()
        onNodeWithText("Sample workspace").performClick()
        onNodeWithText("1. What is ATP?").performClick()
        onNodeWithText("Card novo").assertExists()
        onNodeWithText("Bom: 10 min").performClick()
        onNodeWithText("Se avaliar \"Bom\": próxima revisão em 2026-03-10T15:10:00.000Z (não gravado)")
            .assertExists()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun showsTheWarningWhenAnotherAppMayBeWriting() = runComposeUiTest {
        setContent { App(AppTab.STUDY, { FakeCore(listOf(WRITER_ACTIVE)) }, "/data") }
        onNodeWithText("Abrir").performClick()
        onNodeWithText("Sample workspace").performClick()
        onNodeWithText(WRITER_ACTIVE_MESSAGE).assertExists()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theStudyTabIsHiddenWithoutACore() = runComposeUiTest {
        setContent { App(AppTab.SKELETON) }
        onNodeWithText("Estudo").assertDoesNotExist()
    }
}
