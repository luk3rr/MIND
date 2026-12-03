/*
 * Filename: TimeAndStatsTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.luk3rr.mind.ui.app.TIMER_TAG
import com.luk3rr.mind.ui.app.formatClock
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TimeAndStatsTest {
    private fun core(readOnly: Boolean = false, stats: ScriptedStats = ScriptedStats()) =
        ScriptedCore(ScriptedStudy(cards(1)), readOnly = readOnly, stats = stats)

    @Test
    fun formatsTheClockWithAndWithoutHours() {
        assertEquals("00:09", formatClock(9))
        assertEquals("30:00", formatClock(1_800))
        assertEquals("1:05:09", formatClock(3_909))
    }

    @Test
    fun stopwatchStartsPausesResumesAndStops() = runComposeUiTest {
        val core = core()
        show(core)
        onNodeWithText("Tempo").performClick()
        onNodeWithTag(TIMER_TAG).assertIsDisplayed()
        onNodeWithTag("timer-start").performClick()
        waitForIdle()
        onNodeWithTag("timer-pause").performClick()
        waitForIdle()
        onNodeWithTag("timer-resume").performClick()
        waitForIdle()
        onNodeWithTag("timer-stop").performClick()
        waitForIdle()
        assertEquals(listOf("start", "pause", "resume", "stop"), core.time.calls)
    }

    @Test
    fun readOnlyFolderExplainsWhyTheTimerIsOff() = runComposeUiTest {
        show(core(readOnly = true))
        onNodeWithText("Tempo").performClick()
        onNodeWithTag("time-read-only").assertIsDisplayed()
        onNodeWithTag("timer-start").assertDoesNotExist()
    }

    @Test
    fun showsIntervalsAndDeletesOneAfterConfirming() = runComposeUiTest {
        val core = core()
        show(core)
        onNodeWithText("Tempo").performClick()
        onNodeWithText("Últimos intervalos").assertIsDisplayed()
        onNodeWithText("2026-03-10 · Cards · 30:00 · Biologia").assertIsDisplayed()
        onNodeWithText("2026-03-10 · Cards · 10:00 · Biologia").performScrollTo().assertIsDisplayed()
        onAllNodesWithText("Excluir")[0].performClick()
        onNodeWithText("Excluir este intervalo?").assertIsDisplayed()
        onNodeWithTag("delete-confirm").performClick()
        waitForIdle()
        assertEquals(listOf(1), core.timeReport.deleted)
    }

    @Test
    fun settingsAreSavedAndInvalidOnesExplainTheProblem() = runComposeUiTest {
        val core = core()
        show(core)
        onNodeWithText("Tempo").performClick()
        onNodeWithTag("time-settings-open").performClick()
        onNodeWithText("Meta diária (min)").performTextReplacement("900")
        onNodeWithTag("time-settings-save").performClick()
        waitForIdle()
        onNodeWithText("Use de 0 a 600.").assertIsDisplayed()
        assertEquals(60, core.timeReport.settings.dailyGoalMin)
        onNodeWithText("Meta diária (min)").performTextReplacement("90")
        onNodeWithTag("time-settings-save").performClick()
        waitForIdle()
        assertEquals(90, core.timeReport.settings.dailyGoalMin)
    }

    @Test
    fun timeScreenReportsAReadFailure() = runComposeUiTest {
        val core = core()
        core.timeReport.failList = true
        show(core)
        onNodeWithText("Tempo").performClick()
        onNodeWithText("Não foi possível ler o tempo de estudo.").assertIsDisplayed()
    }

    @Test
    fun statisticsShowStreaksCalibrationAndTheSuggestedMaterial() = runComposeUiTest {
        show(core())
        onNodeWithText("Estatísticas").performClick()
        onNodeWithText("5 dias").assertIsDisplayed()
        onNodeWithText("87%").assertIsDisplayed()
        onNodeWithText("Certeza: 6 de 10 (60%) · excesso de confiança").performScrollTo().assertIsDisplayed()
        onNodeWithText("Notas de aula  ·  sugerido").performScrollTo().assertIsDisplayed()
        onNodeWithText("Tem cards vencidos").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun statisticsInviteStudyingWhenThereIsNothingYet() = runComposeUiTest {
        show(core(stats = ScriptedStats(empty = true)))
        onNodeWithText("Estatísticas").performClick()
        onNodeWithText("Ainda não há revisões nem respostas. Estude alguns cards e volte aqui.").assertIsDisplayed()
    }
}
