/*
 * Filename: AppFakes.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.StatsApi
import com.luk3rr.mind.core.StudyApi
import com.luk3rr.mind.core.TimeApi
import com.luk3rr.mind.core.TimeReportApi
import com.luk3rr.mind.core.WorkspaceSession
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.ItemList
import com.luk3rr.mind.core.contract.Piece
import com.luk3rr.mind.core.contract.Previews
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SecondsBySource
import com.luk3rr.mind.core.contract.StatsCalibrationInput
import com.luk3rr.mind.core.contract.StudyCounts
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
import com.luk3rr.mind.core.contract.TimeStartInput
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStatsInput
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.contract.TodayStudy
import com.luk3rr.mind.core.contract.TodaySummary
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceList
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.core.study.ReviewOutcome
import com.luk3rr.mind.ui.app.MindApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

private val SETTINGS = StudySettingsInfo(20, 40, 0.9, 36_500, "1m 10m", "10m", true)

/** A card whose question and answer are short texts, with the previews of the four ratings. */
fun cardOf(id: Int, isNew: Boolean = true) = CardView(
    itemId = id,
    subtype = "qa",
    topic = "Biologia",
    sourceTitle = "Notas",
    sourcePage = 1,
    isNew = isNew,
    front = listOf(Piece("Pergunta $id", false)),
    back = listOf(Piece("Resposta $id", false)),
    previews = Previews("1 min", "6 min", "3 d", "9 d"),
)

/** The study channels over a list of cards: each card leaves the queue when it is rated. */
class ScriptedStudy(cards: List<CardView>, var failRating: Boolean = false) : StudyApi {
    private val queue = cards.toMutableList()
    val rated = mutableListOf<Pair<Int, Int>>()
    var undone = 0
    val savedSettings = mutableListOf<StudySaveSettingsInput>()
    var extraNewAsked = 0
    var waitingDue: String? = null

    private fun counts() = StudyCounts(0, queue.size, 0, 0, rated.size, 0, queue.size)

    override suspend fun today(input: StudyTodayInput) = Result.Ok(
        TodayStudy(counts(), SETTINGS, SETTINGS, StudyFacets(emptyList<Facet>(), emptyList(), emptyList(), 3, 0)),
    )

    override suspend fun next(input: StudyNextInput): Result<StudyNextOutput> {
        if (input.extraNew != null) extraNewAsked = input.extraNew!!
        val card = input.itemId?.let { id -> cardOf(id) } ?: queue.firstOrNull()
        val waiting = waitingDue?.let { com.luk3rr.mind.core.contract.Waiting(1, it) }
        return Result.Ok(StudyNextOutput(card, counts(), if (card == null) waiting else null, null))
    }

    override suspend fun rate(input: StudyRateInput): Result<EmptyOutput> {
        if (failRating) return fail(ErrorCode.OPEN_FAILED, "Disco cheio.")
        rated += input.itemId to input.rating
        queue.removeAll { it.itemId == input.itemId }
        return Result.Ok(EmptyOutput())
    }

    override suspend fun undo(input: WorkspaceOnlyInput): Result<StudyUndoOutput> {
        val last = rated.removeLastOrNull() ?: return Result.Ok(StudyUndoOutput(null))
        undone += 1
        queue.add(0, cardOf(last.first))
        return Result.Ok(StudyUndoOutput(last.first))
    }

    override suspend fun saveSettings(input: StudySaveSettingsInput): Result<StudySettingsInfo> {
        savedSettings += input
        val newPerDay = input.newPerDay ?: SETTINGS.newPerDay
        if (newPerDay > 500) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                "Configurações de estudo inválidas.",
                listOf(com.luk3rr.mind.core.contract.FieldError("newPerDay", "Use de 0 a 500.")),
            )
        }
        return Result.Ok(SETTINGS.copy(newPerDay = newPerDay))
    }

    override suspend fun summary(input: WorkspaceOnlyInput) = Result.Ok(TodaySummary(2, 3, 1, 0))
}

/** A timer that always says it is idle and remembers the interactions it was told about. */
class ScriptedTime : TimeApi {
    val interactions = mutableListOf<Int?>()
    override val changes: Flow<TimeState> = emptyFlow()

    private fun idle(seconds: Int = 1_800) = TimeState(
        TimeStatus.IDLE, null, null, null, null, 0, null, null, seconds, 60,
        SecondsBySource(
            seconds,
            0,
            0,
            0,
        ),
    )

    override suspend fun state(input: WorkspaceOnlyInput) = Result.Ok(idle())

    override suspend fun start(input: TimeStartInput) = Result.Ok(idle())

    override suspend fun pause(input: WorkspaceOnlyInput) = Result.Ok(idle())

    override suspend fun resume(input: WorkspaceOnlyInput) = Result.Ok(idle())

    override suspend fun stop(input: WorkspaceOnlyInput) = Result.Ok(idle())

    override suspend fun activity(input: TimeActivityInput): Result<EmptyOutput> {
        interactions += input.itemId
        return Result.Ok(EmptyOutput())
    }

    override suspend fun blur(input: WorkspaceOnlyInput) = Result.Ok(EmptyOutput())

    override suspend fun tick(input: WorkspaceOnlyInput) = Result.Ok(EmptyOutput())

    override suspend fun shutdown(input: WorkspaceOnlyInput) = Result.Ok(EmptyOutput())
}

private val UNUSED = fail(ErrorCode.INTERNAL_ERROR, "not used")

private object UnusedTimeReport : TimeReportApi {
    override suspend fun settings(input: WorkspaceOnlyInput) = UNUSED

    override suspend fun saveSettings(input: TimeSaveSettingsInput) = UNUSED

    override suspend fun stats(input: TimeStatsInput) = UNUSED

    override suspend fun sessions(input: TimeSessionsInput) = UNUSED

    override suspend fun deleteSession(input: TimeDeleteSessionInput) = UNUSED
}

private object UnusedStats : StatsApi {
    override suspend fun overview(input: WorkspaceOnlyInput) = UNUSED

    override suspend fun calibration(input: StatsCalibrationInput) = UNUSED

    override suspend fun materials(input: WorkspaceOnlyInput) = UNUSED
}

/** A core with one workspace; [readOnly] is true until the folder is claimed. */
class ScriptedCore(
    override val study: ScriptedStudy,
    override val time: ScriptedTime = ScriptedTime(),
    var readOnly: Boolean = false,
) : CoreApi {
    override val timeReport: TimeReportApi = UnusedTimeReport
    override val stats: StatsApi = UnusedStats
    var claimed = 0
    private val workspace = WorkspaceInfo(1, "Biologia", "2026-03-10T15:00:00.000Z")

    override suspend fun listWorkspaces() = Result.Ok(WorkspaceList(listOf(workspace)))

    override suspend fun openWorkspace(workspaceId: Int): Result<WorkspaceSession> = Result.Ok(
        WorkspaceSession(workspaceId, workspace.name, readOnly),
        if (readOnly) listOf(com.luk3rr.mind.core.store.FOLDER_NOT_CLAIMED) else emptyList(),
    )

    override suspend fun claimDataFolder(workspaceId: Int): Result<WorkspaceSession> {
        claimed += 1
        readOnly = false
        return Result.Ok(WorkspaceSession(workspaceId, workspace.name, false))
    }

    override suspend fun listItems(workspaceId: Int) = Result.Ok(ItemList(emptyList()))

    override suspend fun cardView(workspaceId: Int, itemId: Int) = Result.Ok(cardOf(itemId))

    override suspend fun previewReview(workspaceId: Int, itemId: Int, rating: Rating) =
        Result.Ok(ReviewOutcome("2026-03-10T15:10:00.000Z", 1, 1, 0))
}

/** 2026-03-10T15:00:00.000Z, the clock of the tests. */
const val NOW = 1_773_154_800_000L

fun cards(vararg ids: Int) = ids.map { cardOf(it) }

/** Opens the app on the first workspace of [core], in a window [width] dp wide. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.show(core: ScriptedCore, width: Int = 1000, protectedFolders: Set<String> = emptySet()) {
    setContent {
        Box(Modifier.width(width.dp).fillMaxHeight()) {
            MindApp({ core }, "/data", { NOW }, { 0 }, protectedFolders)
        }
    }
    onNodeWithText("Abrir").performClick()
    onNodeWithText("Biologia").performClick()
    waitForIdle()
}
