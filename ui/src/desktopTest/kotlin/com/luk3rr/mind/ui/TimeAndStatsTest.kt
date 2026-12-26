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
import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.ui.app.STUDY_SCREEN_TAG
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.TIMER_TAG
import com.luk3rr.mind.ui.app.formatClock
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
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
    fun stopwatchStartsPausesResumesAndStops() = runTallUiTest {
        val core = core()
        show(core)
        goTo(Section.TEMPO)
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
    fun readOnlyFolderExplainsWhyTheTimerIsOff() = runTallUiTest {
        show(core(readOnly = true))
        goTo(Section.TEMPO)
        onNodeWithTag("time-read-only").assertIsDisplayed()
        onNodeWithTag("timer-start").assertDoesNotExist()
    }

    @Test
    fun showsIntervalsAndDeletesOneAfterConfirming() = runTallUiTest {
        val core = core()
        show(core)
        goTo(Section.TEMPO)
        onNodeWithText("Últimos intervalos").assertIsDisplayed()
        onCell("interval-1", "30:00").performScrollTo().assertIsDisplayed()
        onCell("interval-2", "10:00").performScrollTo().assertIsDisplayed()
        onAllNodesWithText("Apagar")[0].performClick()
        onNodeWithText("Apagar este intervalo?").assertIsDisplayed()
        onNodeWithTag("delete-confirm").performClick()
        waitForIdle()
        assertEquals(listOf(1), core.timeReport.deleted)
    }

    @Test
    fun escClosesTheQuestionAboutDeletingAnInterval() = runTallUiTest {
        val core = core()
        show(core)
        goTo(Section.TEMPO)
        onAllNodesWithText("Excluir")[0].performScrollTo().performClick()
        escCloses("delete-confirm")
        assertTrue(core.timeReport.deleted.isEmpty())
    }

    @Test
    fun settingsAreSavedAndInvalidOnesExplainTheProblem() = runTallUiTest {
        val core = core()
        show(core)
        goTo(Section.TEMPO)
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
    fun escClosesTheSettingsOfTheTime() = runTallUiTest {
        show(core())
        goTo(Section.TEMPO)
        onNodeWithTag("time-settings-open").performClick()
        escCloses("time-settings-save")
    }

    @Test
    fun timeScreenReportsAReadFailure() = runTallUiTest {
        val core = core()
        core.timeReport.failList = true
        show(core)
        goTo(Section.TEMPO)
        onNodeWithText("Não foi possível ler o tempo de estudo.").assertIsDisplayed()
    }

    @Test
    fun statisticsShowStreaksCalibrationAndTheSuggestedMaterial() = runTallUiTest {
        show(core())
        goTo(Section.ESTATISTICAS)
        onNodeWithText("5 dias").assertIsDisplayed()
        onNodeWithText("87%").assertIsDisplayed()
        onCell("calibration-3", "excesso de confiança").performScrollTo().assertIsDisplayed()
        onCell("progress-1", "Notas de aula").performScrollTo().assertIsDisplayed()
        onNodeWithText("sugerido").performScrollTo().assertIsDisplayed()
        onNodeWithText("Tem cards vencidos").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aMaterialOfTheProgressTableCanBeStudiedOnItsOwn() = runTallUiTest {
        val study = ScriptedStudy(cards(1))
        study.facets = StudyFacets(emptyList(), listOf(Facet(JsonPrimitive(1), "Notas de aula", 1)), emptyList(), 0, 0)
        show(ScriptedCore(study, stats = ScriptedStats()))
        // The study screen is seen first, so that the card it keeps is of the whole queue.
        goTo(Section.ESTUDAR)
        goTo(Section.ESTATISTICAS)
        onNodeWithTag("study-material-1").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag(STUDY_SCREEN_TAG).assertIsDisplayed()
        assertEquals(1, study.asked.last().filter?.materialId)
    }

    @Test
    fun statisticsInviteStudyingWhenThereIsNothingYet() = runTallUiTest {
        show(core(stats = ScriptedStats(empty = true)))
        goTo(Section.ESTATISTICAS)
        onNodeWithText("Ainda não há revisões nem respostas. Estude alguns cards e volte aqui.").assertIsDisplayed()
    }
}
