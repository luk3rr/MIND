/*
 * Filename: TimeScenarioTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.serialization.json.jsonArray
import kotlin.test.Test

/** The study timer against the recorded scenarios. */
class TimeScenarioTest {
    @Test
    fun theManualTimerAndItsReportsAreTheRecordedOnes() {
        replay("manual", "study", "study", scenarioFile("time").getValue("manual").jsonArray).close()
    }

    @Test
    fun theAutomaticCountingPausesByFocusAndIdlenessAndEndsWhenLeftPaused() {
        replay("auto", "study", "study", scenarioFile("time").getValue("auto").jsonArray).close()
    }

    @Test
    fun anIntervalThatCrossesTheTurnoverBelongsToTheDayItStartedOn() {
        replay("rollover", "study", "study", scenarioFile("time").getValue("rollover").jsonArray).close()
    }

    @Test
    fun theTimerRefusesTheRecordedInvalidCalls() {
        replay("refused", "study", "study", scenarioFile("time").getValue("refused").jsonArray).close()
    }

    @Test
    fun theSettingsOfTheTimerAreCheckedAndSavedAsRecorded() {
        replay("time settings", "study", "study", scenarioFile("settings").getValue("time").jsonArray).close()
    }
}
