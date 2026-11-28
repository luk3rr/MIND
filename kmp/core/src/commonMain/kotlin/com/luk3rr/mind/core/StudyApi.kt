/*
 * Filename: StudyApi.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.Calibration
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.MaterialStats
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SessionList
import com.luk3rr.mind.core.contract.StatsCalibrationInput
import com.luk3rr.mind.core.contract.StatsOverview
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
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import kotlinx.coroutines.flow.Flow

/** The channels of studying: `study:*` and `today:summary`. Every method takes the input of its channel. */
interface StudyApi {
    /** `study:today`: the counts of the day, the settings and the facets. */
    suspend fun today(input: StudyTodayInput): Result<TodayStudy>

    /** `study:next`: one card of the queue, with the preview of each rating. */
    suspend fun next(input: StudyNextInput): Result<StudyNextOutput>

    /** `study:rate`: gives a rating to a card and saves the schedule and the review. */
    suspend fun rate(input: StudyRateInput): Result<EmptyOutput>

    /** `study:undo`: reverts the last rating of the workspace; the card is `null` when there was none. */
    suspend fun undo(input: WorkspaceOnlyInput): Result<StudyUndoOutput>

    /** `study:saveSettings`: changes the settings that are sent and answers all of them. */
    suspend fun saveSettings(input: StudySaveSettingsInput): Result<StudySettingsInfo>

    /** `today:summary`: the counts of the library. */
    suspend fun summary(input: WorkspaceOnlyInput): Result<TodaySummary>
}

/** The study timer: `time:state`, `start`, `pause`, `resume`, `stop`, `activity` and `blur`. */
interface TimeApi {
    suspend fun state(input: WorkspaceOnlyInput): Result<TimeState>

    suspend fun start(input: TimeStartInput): Result<TimeState>

    suspend fun pause(input: WorkspaceOnlyInput): Result<TimeState>

    suspend fun resume(input: WorkspaceOnlyInput): Result<TimeState>

    suspend fun stop(input: WorkspaceOnlyInput): Result<TimeState>

    /** `time:activity`: an interaction in a study screen; it starts or keeps the automatic counting. */
    suspend fun activity(input: TimeActivityInput): Result<EmptyOutput>

    /** `time:blur`: the app lost the focus (the window, or the app went to the background). */
    suspend fun blur(input: WorkspaceOnlyInput): Result<EmptyOutput>

    /**
     * Not a channel: the app calls it every few seconds while a workspace is open. The timer looks for idleness and
     * saves the interval that is open now and then.
     */
    suspend fun tick(input: WorkspaceOnlyInput): Result<EmptyOutput>

    /** Not a channel: closes the timer of a workspace before the app or the workspace goes away. */
    suspend fun shutdown(input: WorkspaceOnlyInput): Result<EmptyOutput>

    /** `time:changed`: the state after every change, for the screens to follow. */
    val changes: Flow<TimeState>
}

/** What the timer left behind: `time:sessions`, `deleteSession`, `stats` and the settings. */
interface TimeReportApi {
    suspend fun settings(input: WorkspaceOnlyInput): Result<TimeSettings>

    suspend fun saveSettings(input: TimeSaveSettingsInput): Result<TimeSettings>

    suspend fun stats(input: TimeStatsInput): Result<TimeStats>

    suspend fun sessions(input: TimeSessionsInput): Result<SessionList>

    suspend fun deleteSession(input: TimeDeleteSessionInput): Result<EmptyOutput>
}

/** `stats:overview`, `stats:calibration` and `stats:materials`. */
interface StatsApi {
    suspend fun overview(input: WorkspaceOnlyInput): Result<StatsOverview>

    suspend fun calibration(input: StatsCalibrationInput): Result<Calibration>

    suspend fun materials(input: WorkspaceOnlyInput): Result<MaterialStats>
}
