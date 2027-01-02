/*
 * Filename: AppFakes.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.NotebookApi
import com.luk3rr.mind.core.PracticeApi
import com.luk3rr.mind.core.PretestApi
import com.luk3rr.mind.core.StatsApi
import com.luk3rr.mind.core.StudyApi
import com.luk3rr.mind.core.TimeApi
import com.luk3rr.mind.core.TimeReportApi
import com.luk3rr.mind.core.TopicsApi
import com.luk3rr.mind.core.WorkspaceSession
import com.luk3rr.mind.core.WorkspacesApi
import com.luk3rr.mind.core.contract.ActivityDay
import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.BestDay
import com.luk3rr.mind.core.contract.Calibration
import com.luk3rr.mind.core.contract.CalibrationFlag
import com.luk3rr.mind.core.contract.CalibrationLevel
import com.luk3rr.mind.core.contract.CalibrationTopic
import com.luk3rr.mind.core.contract.CardCreated
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.DayTime
import com.luk3rr.mind.core.contract.DocumentTimeInput
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ErrorCounts
import com.luk3rr.mind.core.contract.ErrorEntry
import com.luk3rr.mind.core.contract.ErrorInfo
import com.luk3rr.mind.core.contract.ErrorsList
import com.luk3rr.mind.core.contract.ErrorsListInput
import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.Feedback
import com.luk3rr.mind.core.contract.FeedbackMode
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.ItemList
import com.luk3rr.mind.core.contract.MakeCardInput
import com.luk3rr.mind.core.contract.MaterialFocus
import com.luk3rr.mind.core.contract.MaterialStat
import com.luk3rr.mind.core.contract.MaterialStats
import com.luk3rr.mind.core.contract.MaterialTime
import com.luk3rr.mind.core.contract.OpenFeedbackInput
import com.luk3rr.mind.core.contract.OpenFeedbackOutput
import com.luk3rr.mind.core.contract.PausedReason
import com.luk3rr.mind.core.contract.PendingCount
import com.luk3rr.mind.core.contract.Piece
import com.luk3rr.mind.core.contract.PracticeAnswerInput
import com.luk3rr.mind.core.contract.PracticeAnswerOutput
import com.luk3rr.mind.core.contract.PracticeCounts
import com.luk3rr.mind.core.contract.PracticeCountsInput
import com.luk3rr.mind.core.contract.PracticeNextInput
import com.luk3rr.mind.core.contract.PracticeNextOutput
import com.luk3rr.mind.core.contract.PracticeQuestionInfo
import com.luk3rr.mind.core.contract.PracticeSaveSettingsInput
import com.luk3rr.mind.core.contract.PracticeSettingsInfo
import com.luk3rr.mind.core.contract.PracticeSettingsPair
import com.luk3rr.mind.core.contract.PretestAnswerInput
import com.luk3rr.mind.core.contract.PretestHistory
import com.luk3rr.mind.core.contract.PretestHistoryInput
import com.luk3rr.mind.core.contract.PretestRound
import com.luk3rr.mind.core.contract.PretestRoundInfo
import com.luk3rr.mind.core.contract.PretestStartInput
import com.luk3rr.mind.core.contract.PretestSummary
import com.luk3rr.mind.core.contract.PretestSummaryInput
import com.luk3rr.mind.core.contract.Previews
import com.luk3rr.mind.core.contract.QuestionOption
import com.luk3rr.mind.core.contract.QuestionView
import com.luk3rr.mind.core.contract.ReleaseBlockInput
import com.luk3rr.mind.core.contract.ReleaseBlockOutput
import com.luk3rr.mind.core.contract.ReleasedCount
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.Retention
import com.luk3rr.mind.core.contract.RetentionDay
import com.luk3rr.mind.core.contract.SecondsBySource
import com.luk3rr.mind.core.contract.SessionInfo
import com.luk3rr.mind.core.contract.SessionList
import com.luk3rr.mind.core.contract.StatsCalibrationInput
import com.luk3rr.mind.core.contract.StatsOverview
import com.luk3rr.mind.core.contract.StatsSummary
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
import com.luk3rr.mind.core.contract.TimeEditSessionInput
import com.luk3rr.mind.core.contract.TimeLeaveInput
import com.luk3rr.mind.core.contract.TimeMode
import com.luk3rr.mind.core.contract.TimeSaveSettingsInput
import com.luk3rr.mind.core.contract.TimeSessionsInput
import com.luk3rr.mind.core.contract.TimeSettings
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeStartInput
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStats
import com.luk3rr.mind.core.contract.TimeStatsInput
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.contract.TodayStudy
import com.luk3rr.mind.core.contract.TodaySummary
import com.luk3rr.mind.core.contract.TopicDeleteInput
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.TopicList
import com.luk3rr.mind.core.contract.TopicMergeInput
import com.luk3rr.mind.core.contract.TopicRenameInput
import com.luk3rr.mind.core.contract.TopicStat
import com.luk3rr.mind.core.contract.TopicTime
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceList
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.WorkspaceRenameInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.core.study.ReviewOutcome
import com.luk3rr.mind.core.sync.SyncApi
import com.luk3rr.mind.ui.app.LocalWindowFullscreen
import com.luk3rr.mind.ui.app.MenuEntry
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

private val SETTINGS = StudySettingsInfo(20, 40, 0.9, 36_500, "1m 10m", "10m", true)

/** A card whose question and answer are short texts, with the previews of the four ratings. */
fun cardOf(id: Int, isNew: Boolean = true, images: kotlinx.serialization.json.JsonObject? = null) = CardView(
    itemId = id,
    subtype = "qa",
    topic = "Biologia",
    sourceTitle = "Notas",
    sourcePage = 1,
    isNew = isNew,
    front = listOf(Piece("Pergunta $id", false)),
    back = listOf(Piece("Resposta $id", false)),
    images = images,
    previews = Previews("1 min", "6 min", "3 d", "9 d"),
)

/** The study channels over a list of cards: each card leaves the queue when it is rated. */
class ScriptedStudy(cards: List<CardView>, var failRating: Boolean = false, var pending: Int = 0) : StudyApi {
    private val queue = cards.toMutableList()
    val rated = mutableListOf<Pair<Int, Int>>()
    var undone = 0
    val savedSettings = mutableListOf<StudySaveSettingsInput>()
    var extraNewAsked = 0
    var waitingDue: String? = null
    var newWaiting = 0
    var facets = StudyFacets(emptyList<Facet>(), emptyList(), emptyList(), 3, 0)
    val asked = mutableListOf<StudyNextInput>()

    private fun counts() = StudyCounts(0, queue.size, 0, newWaiting, rated.size, 0, queue.size)

    /** How many times Today asked for the day. */
    var todayReads = 0

    override suspend fun today(input: StudyTodayInput): Result.Ok<TodayStudy> {
        todayReads++
        return Result.Ok(TodayStudy(counts(), SETTINGS, SETTINGS, facets))
    }

    override suspend fun next(input: StudyNextInput): Result<StudyNextOutput> {
        asked += input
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

    override suspend fun summary(input: WorkspaceOnlyInput) = Result.Ok(TodaySummary(2, 3, 1, pending))
}

/** A timer that follows start, pause, resume and stop, and remembers the interactions it was told about. */
@Suppress("TooManyFunctions") // one function per operation of the timer
class ScriptedTime : TimeApi {
    val interactions = mutableListOf<Int?>()
    val calls = mutableListOf<String>()
    var blurs = 0

    /** The material of each sign of reading, and of each time the reader was left. */
    val readings = mutableListOf<Int?>()
    val left = mutableListOf<TimeLeaveInput>()
    var missed: Int? = null
    var status = TimeStatus.IDLE

    /** What the reader shows: the reading of today, of the open document, and why the count is still. */
    var readingToday = 0
    var documentToday = 0
    var mode = TimeMode.MANUAL
    var reason: PausedReason? = null

    /** The documents whose time was asked for. */
    val asked = mutableListOf<DocumentTimeInput>()
    override val changes: Flow<TimeState> = emptyFlow()

    private fun current(seconds: Int = 1_800) = TimeState(
        status, if (status == TimeStatus.IDLE) null else mode, null, reason, null, 0, null, null, seconds, 60,
        SecondsBySource(seconds, 0, readingToday, 0),
        missed,
    )

    private fun move(call: String, to: TimeStatus): Result<TimeState> {
        calls += call
        status = to
        return Result.Ok(current())
    }

    override suspend fun state(input: WorkspaceOnlyInput) = Result.Ok(current())

    override suspend fun documentSeconds(input: DocumentTimeInput): Result<Int> {
        asked += input
        return Result.Ok(documentToday)
    }

    override suspend fun start(input: TimeStartInput) = move("start", TimeStatus.RUNNING)

    override suspend fun pause(input: WorkspaceOnlyInput) = move("pause", TimeStatus.PAUSED)

    override suspend fun resume(input: WorkspaceOnlyInput) = move("resume", TimeStatus.RUNNING)

    override suspend fun stop(input: WorkspaceOnlyInput) = move("stop", TimeStatus.IDLE)

    override suspend fun activity(input: TimeActivityInput): Result<EmptyOutput> {
        interactions += input.itemId
        if (input.source == ActivitySource.READING) readings += input.materialId
        return Result.Ok(EmptyOutput())
    }

    override suspend fun leave(input: TimeLeaveInput): Result<EmptyOutput> {
        left += input
        return Result.Ok(EmptyOutput())
    }

    override suspend fun blur(): Result<EmptyOutput> {
        blurs += 1
        return Result.Ok(EmptyOutput())
    }

    override suspend fun tick() = Result.Ok(EmptyOutput())

    override suspend fun acceptMissed(input: WorkspaceOnlyInput) = move("acceptMissed", status).also { missed = null }

    override suspend fun dismissMissed(input: WorkspaceOnlyInput) = move("dismissMissed", status).also { missed = null }

    override suspend fun shutdown(input: WorkspaceOnlyInput) = Result.Ok(EmptyOutput())
}

private fun session(id: Int, seconds: Int) = SessionInfo(
    id,
    "2026-03-10T14:00:00.000Z",
    "2026-03-10T14:30:00.000Z",
    seconds,
    TimeSource.CARDS,
    "2026-03-10",
    "Biologia",
    null,
)

/** The reports of the timer with two intervals; deleting one removes it. */
class ScriptedTimeReport(var failList: Boolean = false) : TimeReportApi {
    val sessions = mutableListOf(session(1, 1_800), session(2, 600))
    var settings = TimeSettings(60, 120, true)
    val deleted = mutableListOf<Int>()

    override suspend fun settings(input: WorkspaceOnlyInput) = Result.Ok(settings)

    override suspend fun saveSettings(input: TimeSaveSettingsInput): Result<TimeSettings> {
        val goal = input.dailyGoalMin ?: settings.dailyGoalMin
        if (goal > 600) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                "Configurações inválidas.",
                listOf(FieldError("dailyGoalMin", "Use de 0 a 600.")),
            )
        }
        val idle = input.idleSeconds ?: settings.idleSeconds
        settings = TimeSettings(goal, idle, input.autoEnabled ?: settings.autoEnabled)
        return Result.Ok(settings)
    }

    val asked = mutableListOf<Int>()

    override suspend fun stats(input: TimeStatsInput): Result<TimeStats> {
        asked += input.days
        return Result.Ok(
            TimeStats(
                2_400,
                343,
                BestDay("2026-03-10", 2_400),
                listOf(DayTime("2026-03-09", 0, 0, 0, 0), DayTime("2026-03-10", 1_800, 0, 600, 0)),
                listOf(TopicTime(1, "Biologia", 1_800), TopicTime(null, null, 600)),
                listOf(MaterialTime(1, "Notas de aula", 600)),
            ),
        )
    }

    override suspend fun sessions(input: TimeSessionsInput): Result<SessionList> = if (failList) {
        fail(ErrorCode.OPEN_FAILED, "Disco ilegível.")
    } else {
        Result.Ok(SessionList(sessions.drop(input.offset).take(input.limit ?: sessions.size)))
    }

    val edited = mutableListOf<Pair<Int, Int>>()

    override suspend fun editSession(input: TimeEditSessionInput): Result<EmptyOutput> {
        edited += input.id to input.seconds
        sessions.replaceAll { if (it.id == input.id) it.copy(seconds = input.seconds) else it }
        return Result.Ok(EmptyOutput())
    }

    override suspend fun deleteSession(input: TimeDeleteSessionInput): Result<EmptyOutput> {
        deleted += input.id
        sessions.removeAll { it.id == input.id }
        return Result.Ok(EmptyOutput())
    }
}

private fun topicStat() = TopicStat(1, "Biologia", 10, 0, 20, 18, 0, 0, 20, 0.9, 0.9, null, false)

/** The statistics of a person who studied; [empty] says nothing was reviewed. */
class ScriptedStats(private val empty: Boolean = false) : StatsApi {
    private val summary = StatsSummary(
        if (empty) 0 else 12, 0, 12, 20, false, 5, 9, if (empty) 0 else 140, 0,
    )

    override suspend fun overview(input: WorkspaceOnlyInput) = Result.Ok(
        StatsOverview(
            summary,
            listOf(topicStat()),
            listOf(topicStat().copy(accuracy = 0.4)),
            Retention(
                0.87,
                100,
                listOf(RetentionDay("2026-03-09", 0, 0, null), RetentionDay("2026-03-10", 8, 7, 0.875)),
            ),
            listOf(ActivityDay("2026-03-10", 12, 0, 12)),
        ),
    )

    override suspend fun calibration(input: StatsCalibrationInput) = Result.Ok(
        Calibration(
            true,
            listOf(
                CalibrationLevel(1, 4, 1, 0.25, null),
                CalibrationLevel(2, 6, 4, 0.66, null),
                CalibrationLevel(3, 10, 6, 0.6, CalibrationFlag.OVERCONFIDENT),
            ),
            listOf(CalibrationTopic(1, "Biologia", 3)),
        ),
    )

    override suspend fun materials(input: WorkspaceOnlyInput) = Result.Ok(
        MaterialStats(
            listOf(
                MaterialStat(
                    1, "Notas de aula", 0, 30, 4, 0, 30, 0, 12, 18, 4, 40, 0.9, false, MaterialFocus.DUE, 1.0, true,
                ),
            ),
        ),
    )
}

/** A practice that is not used by the screens under test. */
internal object NoPractice : PracticeApi {
    private val unused = fail(ErrorCode.INTERNAL_ERROR, "not used")

    override suspend fun next(input: PracticeNextInput) = unused

    override suspend fun answer(input: PracticeAnswerInput) = unused

    override suspend fun counts(input: PracticeCountsInput) = unused

    override suspend fun facets(input: WorkspaceOnlyInput) = unused

    override suspend fun settings(input: WorkspaceOnlyInput) = unused

    override suspend fun saveSettings(input: PracticeSaveSettingsInput) = unused

    override suspend fun pendingCount(input: WorkspaceOnlyInput) = unused

    override suspend fun openFeedback(input: OpenFeedbackInput) = unused

    override suspend fun releaseBlock(input: ReleaseBlockInput) = unused

    override suspend fun releaseAbandoned(input: WorkspaceOnlyInput) = unused
}

private fun questionOf(id: Int) = QuestionView(
    id,
    "Pergunta $id?",
    "multiple_choice",
    "Biologia",
    listOf(QuestionOption("A", "Alternativa A"), QuestionOption("B", "Alternativa B")),
)

private fun feedbackOf(attempt: Int, itemId: Int, answer: String) = Feedback(
    attempt, itemId, "Pergunta $itemId?", answer == "B", answer, "B", "Porque sim $itemId.",
    listOf(FeedbackOption("A", "Alternativa A", "Não."), FeedbackOption("B", "Alternativa B", "Sim.")),
    null, "2026-03-10T15:00:00.000Z", "Notas", 3, "Trecho.",
)

/** The practice over a list of questions: the answers follow the feedback mode, as the real core does. */
class ScriptedPractice(
    ids: List<Int>,
    var settings: PracticeSettingsInfo = PracticeSettingsInfo(FeedbackMode.IMMEDIATE, false, false),
) : PracticeApi {
    private val queue = ids.toMutableList()
    val answers = mutableListOf<PracticeAnswerInput>()
    val released = mutableListOf<List<Int>>()
    var waiting = mutableListOf<Int>()
    var pendingToOpen = mutableListOf<Feedback>()
    var failAnswer = false
    private var nextAttempt = 1

    var retry = 0

    private fun counts() = PracticeCounts(
        queue.size,
        retry,
        answers.size,
        answers.count {
            it.answer == "B"
        },
        queue.size,
    )

    /** Every request of a question, to see which filter and which mix the screen asked for. */
    val requests = mutableListOf<PracticeNextInput>()
    var facetsOf = StudyFacets(emptyList(), emptyList(), emptyList(), 0, 0)

    override suspend fun next(input: PracticeNextInput): Result<PracticeNextOutput> {
        requests += input
        val id = queue.firstOrNull { it !in input.exclude.orEmpty() }
        val question = id?.let { PracticeQuestionInfo(questionOf(it), 0, null) }
        return Result.Ok(PracticeNextOutput(question, counts(), null))
    }

    override suspend fun answer(input: PracticeAnswerInput): Result<PracticeAnswerOutput> {
        if (failAnswer) return fail(ErrorCode.OPEN_FAILED, "Disco cheio.")
        answers += input
        queue.remove(input.itemId)
        val attempt = nextAttempt++
        val now = settings.feedback == FeedbackMode.IMMEDIATE
        if (settings.feedback == FeedbackMode.BLOCK) waiting += attempt
        val feedback = feedbackOf(attempt, input.itemId, input.answer).takeIf { now }
        return Result.Ok(PracticeAnswerOutput(attempt, feedback, if (now) "2026-03-10T15:00:00.000Z" else null))
    }

    override suspend fun counts(input: PracticeCountsInput) = Result.Ok(counts())

    override suspend fun facets(input: WorkspaceOnlyInput) = Result.Ok(facetsOf)

    override suspend fun settings(input: WorkspaceOnlyInput) =
        Result.Ok(PracticeSettingsPair(settings, PracticeSettingsInfo(FeedbackMode.IMMEDIATE, false, false)))

    override suspend fun saveSettings(input: PracticeSaveSettingsInput): Result<PracticeSettingsInfo> {
        settings = PracticeSettingsInfo(
            input.feedback ?: settings.feedback,
            input.confidence ?: settings.confidence,
            input.interleave ?: settings.interleave,
        )
        return Result.Ok(settings)
    }

    override suspend fun pendingCount(input: WorkspaceOnlyInput) = Result.Ok(PendingCount(pendingToOpen.size))

    override suspend fun openFeedback(input: OpenFeedbackInput): Result<OpenFeedbackOutput> {
        val entries = pendingToOpen.toList()
        pendingToOpen.clear()
        return Result.Ok(OpenFeedbackOutput(entries, 0))
    }

    override suspend fun releaseBlock(input: ReleaseBlockInput): Result<ReleaseBlockOutput> {
        released += input.attemptIds
        waiting.removeAll(input.attemptIds)
        return Result.Ok(ReleaseBlockOutput(input.attemptIds.map { feedbackOf(it, 40 + it, "A") }))
    }

    override suspend fun releaseAbandoned(input: WorkspaceOnlyInput) = Result.Ok(ReleasedCount(0))
}

/** A pre-test of two questions; the summary scores the answers of the round. */
class ScriptedPretest : PretestApi {
    val answers = mutableListOf<PretestAnswerInput>()
    var rounds = mutableListOf<PretestRoundInfo>()
    var none = false

    override suspend fun start(input: PretestStartInput): Result<PretestRound> {
        if (none) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                "Este material não tem questões para um pré-teste.",
                listOf(FieldError("count", "Gere e aprove questões deste material primeiro.")),
            )
        }
        return Result.Ok(PretestRound("round-1", listOf(questionOf(1), questionOf(2)).take(input.count), 2))
    }

    override suspend fun answer(input: PretestAnswerInput): Result<EmptyOutput> {
        answers += input
        return Result.Ok(EmptyOutput())
    }

    override suspend fun summary(input: PretestSummaryInput): Result<PretestSummary> {
        val entries = answers.mapIndexed { i, a -> feedbackOf(i + 1, a.itemId, a.answer) }
        return Result.Ok(PretestSummary(entries.size, entries.count { it.correct }, entries))
    }

    override suspend fun history(input: PretestHistoryInput) = Result.Ok(PretestHistory(rounds))
}

/** A pre-test that is not used by the screens under test. */
internal object NoPretest : PretestApi {
    private val unused = fail(ErrorCode.INTERNAL_ERROR, "not used")

    override suspend fun start(input: PretestStartInput) = unused

    override suspend fun answer(input: PretestAnswerInput) = unused

    override suspend fun summary(input: PretestSummaryInput) = unused

    override suspend fun history(input: PretestHistoryInput) = unused
}

/** An error notebook that is not used by the screens under test. */
internal object NoNotebook : NotebookApi {
    private val unused = fail(ErrorCode.INTERNAL_ERROR, "not used")

    override suspend fun list(input: ErrorsListInput) = unused

    override suspend fun makeCard(input: MakeCardInput) = unused
}

/** Topics that are not used by the screens under test. */
internal object NoTopics : TopicsApi {
    private val unused = fail(ErrorCode.INTERNAL_ERROR, "not used")

    override suspend fun list(input: WorkspaceOnlyInput) = unused

    override suspend fun rename(input: TopicRenameInput) = unused

    override suspend fun merge(input: TopicMergeInput) = unused

    override suspend fun delete(input: TopicDeleteInput) = unused
}

/** The registry of workspaces: a list that creating, renaming, archiving and deleting change, as the real core does. */
class ScriptedWorkspaces(
    val rows: MutableList<WorkspaceInfo> = mutableListOf(WorkspaceInfo(1, "Biologia", "2026-03-10T15:00:00.000Z")),
) : WorkspacesApi {
    var refusal: String? = null
    var nextId = 2

    private fun taken(name: String, except: Int? = null) =
        rows.any { it.id != except && it.name.trim().lowercase() == name.trim().lowercase() }

    /** Why the change is refused, or `null` when it can be made. */
    private fun refused(name: String, except: Int? = null): Result.Fail? = when {
        refusal != null -> fail(ErrorCode.VALIDATION_ERROR, checkNotNull(refusal))

        taken(name, except) ->
            fail(
                ErrorCode.VALIDATION_ERROR,
                "Já existe um workspace com esse nome.",
                listOf(FieldError("name", "Nome já em uso.")),
            )

        else -> null
    }

    override suspend fun create(input: WorkspaceCreateInput): Result<WorkspaceInfo> {
        refused(input.name)?.let { return it }
        val created = WorkspaceInfo(nextId++, input.name.trim(), "2026-03-10T15:00:00.000Z")
        rows += created
        return Result.Ok(created)
    }

    override suspend fun rename(input: WorkspaceRenameInput): Result<WorkspaceInfo> {
        refused(input.name, input.id)?.let { return it }
        val at = rows.indexOfFirst { it.id == input.id }
        rows[at] = rows[at].copy(name = input.name.trim())
        return Result.Ok(rows[at])
    }

    override suspend fun checkName(name: String, id: Int?): Result<String> = refused(name, id) ?: Result.Ok(name.trim())

    override suspend fun archive(id: Int): Result<WorkspaceInfo> = mark(id, "2026-03-11T15:00:00.000Z")

    override suspend fun restore(id: Int): Result<WorkspaceInfo> = mark(id, null)

    private fun mark(id: Int, at: String?): Result<WorkspaceInfo> {
        refusal?.let { return fail(ErrorCode.VALIDATION_ERROR, it) }
        val row = rows.indexOfFirst { it.id == id }
        rows[row] = rows[row].copy(archivedAt = at)
        return Result.Ok(rows[row])
    }

    override suspend fun delete(input: WorkspaceDeleteInput): Result<EmptyOutput> {
        refusal?.let { return fail(ErrorCode.VALIDATION_ERROR, it) }
        rows.removeAll { it.id == input.id }
        return Result.Ok(EmptyOutput())
    }
}

private fun errorEntry(id: Int, topic: String?, failures: Int, fromQuestion: Boolean = false) = ErrorEntry(
    itemId = id, front = "Card do erro $id", imageCount = 0, topic = topic, sourceTitle = "Notas", sourcePage = 1,
    fromQuestion = fromQuestion, failures = failures, lastErrorAt = "2026-03-10T14:00:00.000Z",
)

/** The notebook with three mistakes in two topics; making a card works once for each question. */
class ScriptedNotebook(var empty: Boolean = false) : NotebookApi {
    val made = mutableSetOf<Int>()
    private val entries =
        listOf(errorEntry(1, "Biologia", 2), errorEntry(2, "Física", 1), errorEntry(3, "Biologia", 0, true))
    private val topics = listOf(TopicInfo(1, "Biologia", 2, 1), TopicInfo(2, "Física", 1, 0))

    override suspend fun list(input: ErrorsListInput): Result<ErrorsList> {
        if (empty) return Result.Ok(ErrorsList(emptyList(), ErrorCounts(0, 0, 0), topics))
        val shown = entries.filter {
            input.topicId == null ||
                it.topic == topics.first { t -> t.id == input.topicId }.name
        }
        return Result.Ok(ErrorsList(shown, ErrorCounts(entries.size, 1, 2), topics))
    }

    override suspend fun makeCard(input: MakeCardInput): Result<CardCreated> =
        Result.Ok(CardCreated(100 + input.questionId, made.add(input.questionId)))
}

/** Topics that renaming, merging and deleting change; a name that is already taken is refused. */
class ScriptedTopics(vararg names: String) : TopicsApi {
    var topics = names.mapIndexed { i, n -> TopicInfo(i + 1, n, 2, 1) }

    override suspend fun list(input: WorkspaceOnlyInput) = Result.Ok(TopicList(topics))

    override suspend fun rename(input: TopicRenameInput): Result<TopicInfo> {
        if (topics.any { it.id != input.topicId && it.name.lowercase() == input.name.trim().lowercase() }) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                "Já existe um tópico com esse nome. Use a mesclagem para juntá-los.",
                listOf(FieldError("name", "Nome já em uso.")),
            )
        }
        topics = topics.map { if (it.id == input.topicId) it.copy(name = input.name.trim()) else it }
        return Result.Ok(topics.first { it.id == input.topicId })
    }

    override suspend fun merge(input: TopicMergeInput): Result<TopicInfo> {
        topics = topics.filter { it.id != input.sourceId }
        return Result.Ok(topics.first { it.id == input.targetId })
    }

    override suspend fun delete(input: TopicDeleteInput): Result<EmptyOutput> {
        topics = topics.filter { it.id != input.topicId }
        return Result.Ok(EmptyOutput())
    }
}

/** A core with one workspace; [readOnly] is true until the folder is claimed. */
class ScriptedCore(
    override val study: ScriptedStudy,
    override val time: ScriptedTime = ScriptedTime(),
    var readOnly: Boolean = false,
    override val timeReport: ScriptedTimeReport = ScriptedTimeReport(),
    override val stats: StatsApi = ScriptedStats(),
    override val practice: PracticeApi = NoPractice,
    override val pretest: PretestApi = NoPretest,
    override val notebook: NotebookApi = NoNotebook,
    override val topics: TopicsApi = NoTopics,
    override val workspaces: ScriptedWorkspaces = ScriptedWorkspaces(),
    override val library: ScriptedLibrary = ScriptedLibrary(),
    override val review: com.luk3rr.mind.core.ReviewApi = NoReview,
    override val authoring: com.luk3rr.mind.core.AuthoringApi = NoAuthoring,
    override val images: com.luk3rr.mind.core.ImageApi = NoImages,
    override val imports: com.luk3rr.mind.core.ImportApi = ScriptedImport(),
    override val backup: com.luk3rr.mind.core.BackupApi = ScriptedBackup(),
    override val settings: com.luk3rr.mind.core.SettingsApi =
        ScriptedSettings(com.luk3rr.mind.core.contract.KeySource.STORED, "2026-03-01T00:00:00.000Z"),
    override val assist: com.luk3rr.mind.core.AssistApi = ScriptedAssist(),
    override val generation: com.luk3rr.mind.core.GenerationApi = ScriptedGeneration(),
    override val chat: com.luk3rr.mind.core.ChatApi = ScriptedChat(),
    override val materials: com.luk3rr.mind.core.MaterialImportApi = ScriptedMaterials(library),
    override val reader: com.luk3rr.mind.core.ReaderApi = ScriptedReader(),
    override val selection: com.luk3rr.mind.core.SelectionApi = ScriptedSelection(),
    override val updates: com.luk3rr.mind.core.UpdateApi = ScriptedUpdates(),
    override val dataFolder: com.luk3rr.mind.core.DataFolderApi = ScriptedDataFolder(),
    override val planning: com.luk3rr.mind.core.PlanningApi = ScriptedPlanning(),
    override val tags: com.luk3rr.mind.core.MaterialTagApi = ScriptedTags(library),
    override val collections: com.luk3rr.mind.core.CollectionsApi = ScriptedCollections(),
    override val acervo: com.luk3rr.mind.core.AcervoApi = object : com.luk3rr.mind.core.AcervoApi {},
    override val ink: ScriptedInk = ScriptedInk(),
    override val mentions: com.luk3rr.mind.core.mentions.MentionsApi =
        object : com.luk3rr.mind.core.mentions.MentionsApi {},
) : CoreApi {
    var claimed = 0

    /** The workspaces are of an earlier version and the folder has no marker yet. */
    var olderUnclaimed = false
    var catalog: List<com.luk3rr.mind.core.contract.ItemInfo> = emptyList()
    private val workspace get() = workspaces.rows.first()

    override suspend fun listWorkspaces(): Result<WorkspaceList> {
        val (archived, active) = workspaces.rows.partition { it.archivedAt != null }
        return Result.Ok(WorkspaceList(active, archived))
    }

    override suspend fun openWorkspace(workspaceId: Int): Result<WorkspaceSession> {
        if (olderUnclaimed) return Result.Fail(ErrorInfo(ErrorCode.ARCHIVE_INCOMPATIBLE, "Versão anterior."))
        return Result.Ok(
            WorkspaceSession(workspaceId, workspace.name, readOnly),
            if (readOnly) listOf(com.luk3rr.mind.core.store.FOLDER_NOT_CLAIMED) else emptyList(),
        )
    }

    override suspend fun needsClaimToOpen(workspaceId: Int) = olderUnclaimed

    override suspend fun claimDataFolder(workspaceId: Int): Result<WorkspaceSession> {
        claimed += 1
        readOnly = false
        olderUnclaimed = false
        return Result.Ok(WorkspaceSession(workspaceId, workspace.name, false))
    }

    override suspend fun listItems(workspaceId: Int) = Result.Ok(ItemList(catalog))

    override suspend fun cardView(workspaceId: Int, itemId: Int) = Result.Ok(cardOf(itemId))

    override suspend fun previewReview(workspaceId: Int, itemId: Int, rating: Rating) =
        Result.Ok(ReviewOutcome("2026-03-10T15:10:00.000Z", 1, 1, 0))
}

/** 2026-03-10T15:00:00.000Z, the clock of the tests. */
const val NOW = 1_773_154_800_000L

fun cards(vararg ids: Int) = ids.map { cardOf(it) }

/**
 * A test in a window tall enough for a whole screen: what these tests are about is what the screens do, and the height
 * of their letters differs from one machine to another.
 */
@OptIn(ExperimentalTestApi::class)
fun runTallUiTest(test: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(TALL_WIDTH, TALL_HEIGHT) { test() }

private const val TALL_WIDTH = 1024
private const val TALL_HEIGHT = 1600

/** Goes to a screen the way the person does: its entry of the menu and, where the entry has several, its tab. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.goTo(section: Section) {
    val entry = MenuEntry.of(section)
    onNodeWithTag("menu-${entry.name}").performClick()
    waitForIdle()
    if (entry.tabs.first().section != section) onNodeWithTag("tab-${section.name}").performClick()
}

/** Opens the app on the first workspace of [core], in a window [width] dp wide. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.show(
    core: ScriptedCore,
    width: Int = 1000,
    keyboardHints: Boolean = true,
    sync: SyncApi? = null,
    scanQr: (suspend () -> String?)? = null,
    pickFile: com.luk3rr.mind.ui.app.FileChooser? = null,
    pickFiles: com.luk3rr.mind.ui.app.MultiFileChooser? = null,
    saveFile: com.luk3rr.mind.ui.app.FileSaver? = null,
    saveBackup: com.luk3rr.mind.ui.app.BackupSaver? = null,
    chooseBackup: com.luk3rr.mind.ui.app.BackupChooser? = null,
    readerWindow: com.luk3rr.mind.ui.app.ReaderWindowHost? = null,
    quickSwitch: com.luk3rr.mind.ui.app.QuickSwitch? = null,
    updates: com.luk3rr.mind.ui.app.UpdateNotices? = null,
    memory: com.luk3rr.mind.ui.app.SessionMemory? = null,
    back: TestBack? = null,
    pdfKeys: com.luk3rr.mind.ui.app.PdfKeys? = null,
    fullscreen: ((Boolean) -> Unit)? = null,
    mcp: com.luk3rr.mind.core.mcp.McpControl? = null,
    density: Density? = null,
) {
    val esc = back ?: TestBack()
    shownBack = esc
    setContent {
        esc.Attach()
        CompositionLocalProvider(
            LocalWindowFullscreen provides fullscreen,
            LocalDensity provides (density ?: LocalDensity.current),
        ) {
            Box(Modifier.width(width.dp).fillMaxHeight()) {
                MindApp(
                    { core },
                    "/data",
                    { NOW },
                    { 0 },
                    keyboardHints,
                    openSync = sync?.let { api -> { _: String, _: CoreApi -> api } },
                    scanQr = scanQr,
                    pickFile = pickFile,
                    pickFiles = pickFiles,
                    saveFile = saveFile,
                    saveBackup = saveBackup,
                    chooseBackup = chooseBackup,
                    readerWindow = readerWindow,
                    quickSwitch = quickSwitch,
                    updates = updates,
                    memory = memory,
                    pdfKeys = pdfKeys,
                    mcp = mcp,
                )
            }
        }
    }
    onNodeWithText("Abrir").performClick()
    onNodeWithTag("open-1").performClick()
    waitForIdle()
}

/** A small library that answers from lists and remembers what it was asked; its pages hold two chunks. */
@Suppress("TooManyFunctions") // one function per channel of the library
class ScriptedLibrary(
    val materials: MutableList<com.luk3rr.mind.core.contract.MaterialView> = mutableListOf(),
    val chunks: MutableMap<Int, MutableList<com.luk3rr.mind.core.contract.ChunkInfo>> = mutableMapOf(),
    var hits: List<com.luk3rr.mind.core.contract.SearchHit> = emptyList(),
) : com.luk3rr.mind.core.LibraryApi {
    val calls = mutableListOf<String>()
    private val size = 2

    /** The materials whose original is not on this device. */
    var missing: List<Int> = emptyList()

    /** The bytes of a cover, by whether it was asked to be drawn again; none by default. */
    var covers: (redraw: Boolean) -> ByteArray? = { null }

    override suspend fun cover(input: com.luk3rr.mind.core.contract.MaterialIdInput, redraw: Boolean) =
        Result.Ok(covers(redraw))

    override suspend fun missingOriginals(input: com.luk3rr.mind.core.contract.WorkspaceOnlyInput) =
        Result.Ok(com.luk3rr.mind.core.contract.MissingOriginals(missing))

    /** The refusal of opening an original; with none, the file opens. */
    var openRefusal: String? = null
    override val opensOriginals = true

    override suspend fun openOriginal(input: com.luk3rr.mind.core.contract.MaterialIdInput): Result<EmptyOutput> {
        calls += "original:${input.id}"
        return openRefusal?.let { fail(ErrorCode.OPEN_FAILED, it) } ?: Result.Ok(EmptyOutput())
    }

    override suspend fun list(input: WorkspaceOnlyInput) = Result.Ok(listing())

    internal fun listing() = com.luk3rr.mind.core.contract.MaterialList(
        materials.toList(),
        materials.flatMap { it.tags }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() },
    )

    internal fun replace(list: List<com.luk3rr.mind.core.contract.MaterialView>) {
        materials.clear()
        materials += list
    }

    override suspend fun rename(
        input: com.luk3rr.mind.core.contract.MaterialRenameInput,
    ): Result<com.luk3rr.mind.core.contract.MaterialView> {
        calls += "rename:${input.id}:${input.title}"
        if (input.title.isBlank()) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                "O nome do material não pode ser vazio.",
                listOf(com.luk3rr.mind.core.contract.FieldError("title", "Informe um nome.")),
            )
        }
        return update(input.id) { it.copy(title = input.title.trim()) }
    }

    override suspend fun setRead(
        input: com.luk3rr.mind.core.contract.MaterialReadInput,
    ): Result<com.luk3rr.mind.core.contract.MaterialView> {
        calls += "read:${input.id}:${input.read}"
        return update(input.id) { it.copy(read = input.read) }
    }

    override suspend fun setSubject(
        input: com.luk3rr.mind.core.contract.MaterialSubjectInput,
    ): Result<com.luk3rr.mind.core.contract.MaterialView> {
        calls += "subject:${input.id}:${input.subject}"
        val informed = input.subject?.trim()?.ifEmpty { null }
        return update(input.id) {
            it.copy(
                subject = com.luk3rr.mind.core.contract.SubjectInfo(
                    informed ?: it.title,
                    if (informed !=
                        null
                    ) {
                        com.luk3rr.mind.core.contract.SubjectSource.INFORMED
                    } else {
                        com.luk3rr.mind.core.contract.SubjectSource.TITLE
                    },
                    informed,
                    null,
                ),
            )
        }
    }

    private fun update(
        id: Int,
        change: (com.luk3rr.mind.core.contract.MaterialView) -> com.luk3rr.mind.core.contract.MaterialView,
    ): Result<com.luk3rr.mind.core.contract.MaterialView> {
        val index = materials.indexOfFirst { it.id == id }
        if (index < 0) return fail(ErrorCode.MATERIAL_NOT_FOUND, "Não existe material com id $id.")
        materials[index] = change(materials[index])
        return Result.Ok(materials[index])
    }

    override suspend fun delete(input: com.luk3rr.mind.core.contract.MaterialIdInput): Result<EmptyOutput> {
        calls += "delete:${input.id}"
        materials.removeAll { it.id == input.id }
        return Result.Ok(EmptyOutput())
    }

    override suspend fun chunks(
        input: com.luk3rr.mind.core.contract.ChunksInput,
    ): Result<com.luk3rr.mind.core.contract.ChunkPage> {
        calls += "chunks:${input.materialId}:${input.offset}:${input.chunkId}:${input.role}"
        val material =
            materials.firstOrNull { it.id == input.materialId }
                ?: return fail(ErrorCode.MATERIAL_NOT_FOUND, "Não existe material com id ${input.materialId}.")
        val all = chunks[input.materialId].orEmpty().filter {
            when (input.role) {
                null -> true
                "none" -> it.role == null
                else -> it.role?.wire == input.role
            }
        }
        var start = input.offset ?: 0
        input.chunkId?.let { id -> all.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { start = it - it % size } }
        return Result.Ok(
            com.luk3rr.mind.core.contract.ChunkPage(
                material,
                all.drop(start).take(size),
                all.size,
                start,
                if (start > 0) maxOf(start - size, 0) else null,
                if (start + size < all.size) start + size else null,
            ),
        )
    }

    override suspend fun setChunkLabel(
        input: com.luk3rr.mind.core.contract.ChunkLabelInput,
    ): Result<com.luk3rr.mind.core.contract.ChunkInfo> {
        calls += "label:${input.chunkId}:${input.role}:${input.startsUnit}"
        for (list in chunks.values) {
            val index = list.indexOfFirst { it.id == input.chunkId }
            if (index >= 0) {
                list[index] = list[index].copy(
                    role = input.role ?: list[index].role,
                    startsUnit = input.startsUnit ?: list[index].startsUnit,
                )
                return Result.Ok(list[index])
            }
        }
        return fail(ErrorCode.VALIDATION_ERROR, "Trecho não encontrado.")
    }

    override suspend fun search(
        input: com.luk3rr.mind.core.contract.SearchInput,
    ): Result<com.luk3rr.mind.core.contract.SearchOutput> {
        calls += "search:${input.query}"
        return Result.Ok(com.luk3rr.mind.core.contract.SearchOutput(hits))
    }
}

/** A review nobody is expected to open. */
object NoReview : com.luk3rr.mind.core.ReviewApi {
    private val unused: Nothing get() = error("not used")

    override suspend fun generations(input: com.luk3rr.mind.core.contract.WorkspaceOnlyInput) = unused

    override suspend fun list(input: com.luk3rr.mind.core.contract.ReviewListInput) = unused

    override suspend fun get(input: com.luk3rr.mind.core.contract.ReviewItemInput) = unused

    override suspend fun approve(input: com.luk3rr.mind.core.contract.ReviewIdsInput) = unused

    override suspend fun discard(input: com.luk3rr.mind.core.contract.ReviewIdsInput) = unused

    override suspend fun approveAll(input: com.luk3rr.mind.core.contract.ReviewRunInput) = unused

    override suspend fun edit(input: com.luk3rr.mind.core.contract.ReviewEditInput) = unused

    override suspend fun discardApproved(input: com.luk3rr.mind.core.contract.ReviewItemInput) = unused

    override suspend fun restore(input: com.luk3rr.mind.core.contract.ReviewItemInput) = unused

    override suspend fun bulk(input: com.luk3rr.mind.core.contract.BulkInput) = unused
}

/** Authoring nobody is expected to use. */
object NoAuthoring : com.luk3rr.mind.core.AuthoringApi {
    override suspend fun create(input: com.luk3rr.mind.core.contract.CreateItemInput) = error("not used")

    override suspend fun resolveSource(input: com.luk3rr.mind.core.contract.ResolveSourceInput) = error("not used")
}

/** Pictures that are never there. */
object NoImages : com.luk3rr.mind.core.ImageApi {
    override suspend fun put(input: com.luk3rr.mind.core.contract.ImagePutInput) = error("not used")

    override suspend fun stats(input: WorkspaceOnlyInput) =
        Result.Ok(com.luk3rr.mind.core.contract.ImageStats(0, 0L, 0, 0L))

    override suspend fun sweep(input: com.luk3rr.mind.core.contract.ImageSweepInput) =
        Result.Ok(com.luk3rr.mind.core.contract.ImageSweepOutput(0, 0L))

    override suspend fun get(input: com.luk3rr.mind.core.contract.ImageGetInput) = com.luk3rr.mind.core.contract.fail(
        com.luk3rr.mind.core.contract.ErrorCode.IMAGE_NOT_FOUND,
        "A imagem não foi encontrada.",
    )
}

/** The model's help: answers the proposal it is given, or the refusal it is told to give. */
class ScriptedAssist(var proposal: com.luk3rr.mind.core.contract.ItemDraft? = null, var refusal: String? = null) :
    com.luk3rr.mind.core.AssistApi {
    val asked = mutableListOf<com.luk3rr.mind.core.contract.AssistInput>()

    override suspend fun improve(
        input: com.luk3rr.mind.core.contract.AssistInput,
    ): com.luk3rr.mind.core.contract.Result<com.luk3rr.mind.core.contract.AssistProposal> {
        asked += input
        refusal?.let {
            return com.luk3rr.mind.core.contract.fail(com.luk3rr.mind.core.contract.ErrorCode.PROVIDER_ERROR, it)
        }
        return com.luk3rr.mind.core.contract.Result.Ok(
            com.luk3rr.mind.core.contract.AssistProposal(proposal ?: input.draft, 0.0001),
        )
    }
}

/** Adds a material that is already read, or refuses the files it is told to refuse. */
class ScriptedMaterials(private val library: ScriptedLibrary?, var refusal: String? = null) :
    com.luk3rr.mind.core.MaterialImportApi {
    val files = mutableListOf<String>()

    override suspend fun importFiles(
        workspaceId: Int,
        files: List<com.luk3rr.mind.core.ingestion.MaterialFile>,
    ): com.luk3rr.mind.core.contract.Result<com.luk3rr.mind.core.contract.MaterialImportOutput> {
        this.files += files.map { it.name }
        val error = refusal
        if (error != null) {
            return com.luk3rr.mind.core.contract.Result.Ok(
                com.luk3rr.mind.core.contract.MaterialImportOutput(
                    emptyList(),
                    files.map { com.luk3rr.mind.core.contract.MaterialFileError(it.name, error) },
                ),
            )
        }
        val added = files.map { file ->
            material((library?.materials?.maxOfOrNull { it.id } ?: 0) + 1, file.name.substringBeforeLast('.'))
                .also { library?.materials?.add(0, it) }
        }
        return com.luk3rr.mind.core.contract.Result.Ok(
            com.luk3rr.mind.core.contract.MaterialImportOutput(added, emptyList()),
        )
    }

    override suspend fun awaitJobs() = Unit

    val analyzed = mutableListOf<Int>()
    val pages = mutableListOf<String>()

    override val readsWebPages = true

    override suspend fun importUrl(
        workspaceId: Int,
        url: String,
    ): com.luk3rr.mind.core.contract.Result<com.luk3rr.mind.core.contract.MaterialView> {
        pages += url
        if (!url.startsWith("http")) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                "Use um endereço http.",
                listOf(com.luk3rr.mind.core.contract.FieldError("url", "Use um endereço http.")),
            )
        }
        val added = material((library?.materials?.maxOfOrNull { it.id } ?: 0) + 1, "exemplo.com")
        library?.materials?.add(0, added)
        return com.luk3rr.mind.core.contract.Result.Ok(added)
    }

    override val extensions = listOf("md", "markdown", "txt", "pdf", "docx")

    /** An analysis of the script ends at once; with a [refusal] it is not accepted. */
    override suspend fun analyze(
        input: com.luk3rr.mind.core.contract.MaterialIdInput,
    ): com.luk3rr.mind.core.contract.Result<com.luk3rr.mind.core.contract.AnalyzeOutput> {
        analyzed += input.id
        refusal?.let { return fail(ErrorCode.PROVIDER_KEY_MISSING, it) }
        val info = com.luk3rr.mind.core.contract.AnalysisInfo(
            com.luk3rr.mind.core.contract.AnalysisState.DONE,
            null,
            null,
            null,
            null,
        )
        val materials = checkNotNull(library).materials
        val index = materials.indexOfFirst { it.id == input.id }
        materials[index] = materials[index].copy(analysis = info)
        return com.luk3rr.mind.core.contract.Result.Ok(com.luk3rr.mind.core.contract.AnalyzeOutput(true, info))
    }
}

/** Tags over a [ScriptedLibrary]: they change its lists and remember what they were asked. */
class ScriptedTags(private val library: ScriptedLibrary) : com.luk3rr.mind.core.MaterialTagApi {
    val calls = mutableListOf<String>()

    override suspend fun changeTags(
        input: com.luk3rr.mind.core.contract.MaterialTagsInput,
    ): Result<com.luk3rr.mind.core.contract.MaterialList> {
        calls += "tags:${input.ids}:+${input.add}:-${input.remove}"
        library.replace(
            library.materials.map { material ->
                if (material.id !in input.ids) {
                    material
                } else {
                    val kept = material.tags.filter { tag -> input.remove.none { it.equals(tag, ignoreCase = true) } }
                    val added = input.add.filter { tag -> kept.none { it.equals(tag, ignoreCase = true) } }
                    material.copy(tags = (kept + added).sortedBy { it.lowercase() })
                }
            },
        )
        return Result.Ok(library.listing())
    }
}

/** The drawings kept in memory, by document. */
class ScriptedInk : com.luk3rr.mind.core.InkApi {
    val kept = mutableMapOf<com.luk3rr.mind.core.ink.InkDocument, Map<String, com.luk3rr.mind.core.ink.InkMark>>()

    /** The marks of every document that are not erased. */
    fun marks() = kept.values.flatMap { it.values }.filterNot { it.deleted }

    override suspend fun load(document: com.luk3rr.mind.core.ink.InkDocument) =
        Result.Ok(kept[document].orEmpty().values.filterNot { it.deleted })

    override suspend fun save(
        document: com.luk3rr.mind.core.ink.InkDocument,
        marks: List<com.luk3rr.mind.core.ink.InkMark>,
    ): Result<com.luk3rr.mind.core.contract.EmptyOutput> {
        kept[document] = kept[document].orEmpty() + marks.associateBy { it.uid }
        return Result.Ok(com.luk3rr.mind.core.contract.EmptyOutput())
    }
}
