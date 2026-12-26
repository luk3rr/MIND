/*
 * Filename: StatsChartsTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.columnAt
import com.luk3rr.mind.ui.app.formatDuration
import com.luk3rr.mind.ui.app.shortDay
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class StatsChartsTest {
    private val study = ScriptedStudy(cards(1))

    private fun ComposeUiTest.openStats(core: ScriptedCore = ScriptedCore(study)) {
        show(core)
        goTo(Section.ESTATISTICAS)
        waitForIdle()
    }

    @Test
    fun writesDaysDurationsAndFindsTheColumnUnderThePointer() {
        assertEquals("10/03", shortDay("2026-03-10"))
        assertEquals("hoje", shortDay("hoje"))
        assertEquals("45 min", formatDuration(2_700))
        assertEquals("1 h 05 min", formatDuration(3_900))
        assertEquals(0, columnAt(-5f, 100f, 4))
        assertEquals(2, columnAt(60f, 100f, 4))
        assertEquals(3, columnAt(100f, 100f, 4))
        assertEquals(0, columnAt(10f, 0f, 4))
    }

    @Test
    fun touchingADayOfAChartSaysItsNumbers() = runComposeUiTest {
        openStats()
        onNodeWithTag("retention-plot").performScrollTo().performTouchInput { click(centerRight) }
        waitForIdle()
        onNodeWithTag("retention-readout").assertTextEquals("10/03: 88% em 8 revisões")
        onNodeWithTag("retention-plot").performTouchInput { click(centerLeft) }
        waitForIdle()
        onNodeWithTag("retention-readout").assertTextEquals("09/03: sem revisões")
        onNodeWithTag("time-plot").performScrollTo().performTouchInput { click(centerRight) }
        waitForIdle()
        onNodeWithTag("time-readout").assertTextEquals("10/03: Cards 30 min, Leitura 10 min")
    }

    @Test
    fun theSameNumbersAreShownAsATable() = runComposeUiTest {
        openStats()
        onNodeWithTag("activity-table").performScrollTo().performClick()
        waitForIdle()
        onCell("activity-row-10/03", "12").performScrollTo().assertIsDisplayed()
        onNodeWithTag("activity-table").performScrollTo().performClick()
        onCell("activity-row-10/03", "12").assertDoesNotExist()
    }

    @Test
    fun timeStudiedIsShownForAWeekOrAMonth() = runComposeUiTest {
        val core = ScriptedCore(study)
        openStats(core)
        onNodeWithTag("time-totals").performScrollTo()
            .assertTextEquals("Total 40 min · média 5 min por dia · melhor dia 10/03 (40 min)")
        onCell("share-Biologia", "75%").performScrollTo().assertIsDisplayed()
        onCell("share-Sem tópico", "25%").performScrollTo().assertIsDisplayed()
        onCell("share-Notas de aula", "25%").performScrollTo().assertIsDisplayed()
        onNodeWithTag("period-30").performScrollTo().performClick()
        waitForIdle()
        assertEquals(listOf(7, 30), core.timeReport.asked.takeLast(2), "the week first, then the month")
    }

    @Test
    fun theDailyGoalIsChangedFromTheStatistics() = runComposeUiTest {
        openStats()
        onNodeWithTag("stats-goal-edit").performScrollTo().performClick()
        onNodeWithTag("stats-goal-field").performTextReplacement("muitos")
        onNodeWithTag("stats-goal-save").performClick()
        waitForIdle()
        onNodeWithText("Informe a meta como um número.").assertIsDisplayed()
        onNodeWithTag("stats-goal-field").performTextReplacement("35")
        onNodeWithTag("stats-goal-save").performClick()
        waitForIdle()
        assertEquals(35, study.savedSettings.single().dailyGoal)
        onNodeWithTag("stats-goal-field").assertDoesNotExist()
    }

    @Test
    fun escClosesTheDialogOfTheDailyGoal() = runComposeUiTest {
        openStats()
        onNodeWithTag("stats-goal-edit").performScrollTo().performClick()
        escCloses("stats-goal-field")
    }

    @Test
    fun aWeakTopicOpensTheGenerationAboutIt() = runComposeUiTest {
        val review = ScriptedReview()
        val library = library()
        openStats(
            ScriptedCore(
                study,
                library = library,
                materials = ScriptedMaterials(library),
                review = review,
                generation = ScriptedGeneration(review),
                topics = ScriptedTopics("Biologia"),
            ),
        )
        onCell("weak-1", "40%").performScrollTo().assertIsDisplayed()
        onNodeWithTag("weak-train-1").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("training-banner").assertIsDisplayed()
    }
}
