/*
 * Filename: StudyTabTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.StudyApi
import com.luk3rr.mind.core.WorkspaceSession
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.contract.ItemList
import com.luk3rr.mind.core.contract.Piece
import com.luk3rr.mind.core.contract.Previews
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyNextInput
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudySaveSettingsInput
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceList
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.WRITER_ACTIVE
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.core.study.ReviewOutcome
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

private class FakeCore(private val warnings: List<String> = emptyList()) : CoreApi {
    override val study: StudyApi = NoStudy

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
