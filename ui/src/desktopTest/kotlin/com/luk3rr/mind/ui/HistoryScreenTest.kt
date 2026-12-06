/*
 * Filename: HistoryScreenTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.sync.Direction
import com.luk3rr.mind.core.sync.Effect
import com.luk3rr.mind.core.sync.ExchangeItems
import com.luk3rr.mind.core.sync.HistoryEntry
import com.luk3rr.mind.core.sync.HistoryKind
import com.luk3rr.mind.core.sync.HistoryResult
import com.luk3rr.mind.core.sync.KindSummary
import com.luk3rr.mind.core.sync.NamedChange
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.SyncHistory
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

private fun entry(
    id: String,
    ago: Long,
    result: HistoryResult,
    direction: Direction = Direction.RECEIVED,
    items: ExchangeItems = ExchangeItems(),
) = HistoryEntry(id, NOW - ago, "tablet", "Tablet", direction, result, "sync-1", "Biologia", items)

private val STUDY = ExchangeItems(
    listOf(
        KindSummary(
            HistoryKind.CARD,
            2,
            listOf(
                NamedChange("O que é a bomba de sódio e potássio?", Effect.CREATED),
                NamedChange("Defina osmose.", Effect.DELETED),
            ),
        ),
        KindSummary(HistoryKind.REVIEW, 20, subjects = 12),
        KindSummary(HistoryKind.MATERIAL, 1, listOf(NamedChange("Capítulo 3: membrana celular", Effect.CHANGED))),
    ),
    replaced = 1,
)

/** Fictitious exchanges, one of each outcome. */
internal val HISTORY = SyncHistory(
    NOW,
    listOf(
        entry("1", 0, HistoryResult.DONE, items = STUDY),
        entry(
            "2",
            DAY,
            HistoryResult.UNCONFIRMED,
            Direction.SENT,
            ExchangeItems(listOf(KindSummary(HistoryKind.REVIEW, 14, subjects = 9))),
        ),
        entry("3", DAY + HOUR, HistoryResult.FAILED).copy(reason = "A conexão caiu. Nada foi alterado neste aparelho"),
        entry("4", 3 * DAY, HistoryResult.DONE).copy(wholeCopy = true),
    ),
)

@OptIn(ExperimentalTestApi::class)
class HistoryScreenTest {
    private fun ComposeUiTest.openHistory(sync: ScriptedSync, failing: SyncException? = null) {
        show(ScriptedCore(ScriptedStudy(cards(1))), sync = sync)
        goTo(Section.DISPOSITIVOS)
        waitForIdle()
        sync.failure = failing
        onNodeWithTag("sync-history").performClick()
        waitForIdle()
    }

    @Test
    fun theExchangesAreListedWithWhatTheyCarriedAndHowTheyEnded() = runComposeUiTest {
        openHistory(ScriptedSync(status()).also { it.past = HISTORY })
        onNodeWithText("Histórico da sincronização").assertIsDisplayed()
        onNodeWithText("hoje 15:00").assertIsDisplayed()
        onNodeWithText("Sem confirmação").assertIsDisplayed()
        onNodeWithText("Falhou").assertIsDisplayed()
        onNodeWithTag("history-1").performClick()
        waitForIdle()
        // What the narrow window left out of the line is under it once it is opened.
        onNodeWithText("2 cards, 20 revisões, 1 material").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun exchangesJoinedInOneLineShowTheRangeOfHours() = runComposeUiTest {
        val joined = entry("1", 0, HistoryResult.DONE, items = STUDY).copy(fromMs = NOW - 6 * 60_000L)
        openHistory(ScriptedSync(status()).also { it.past = SyncHistory(NOW, listOf(joined)) })
        onNodeWithText("hoje 14:54–15:00").assertIsDisplayed()
    }

    @Test
    fun aLineOpensWithTheNamesOfWhatTravelled() = runComposeUiTest {
        openHistory(ScriptedSync(status()).also { it.past = HISTORY })
        onNodeWithTag("history-1").performClick()
        waitForIdle()
        onNodeWithText("Defina osmose.").performScrollTo().assertIsDisplayed()
        onNodeWithText("apagado").assertIsDisplayed()
        onNodeWithText("20 revisões de 12 cards").performScrollTo().assertIsDisplayed()
        onNodeWithText("1 versão que perdeu para uma mais recente fica guardada neste aparelho.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun aFailureOpensWithItsReason() = runComposeUiTest {
        openHistory(ScriptedSync(status()).also { it.past = HISTORY })
        onNodeWithTag("history-3").performClick()
        waitForIdle()
        onNodeWithText("A conexão caiu. Nada foi alterado neste aparelho. A próxima troca tenta de novo.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun anEmptyHistorySaysSoAndGoesBack() = runComposeUiTest {
        openHistory(ScriptedSync(status()))
        onNodeWithText("Nenhuma troca com mudanças ainda.").assertIsDisplayed()
        onNodeWithTag("history-empty-back").performClick()
        waitForIdle()
        onNodeWithTag("sync-pair-new").assertIsDisplayed()
    }

    @Test
    fun aHistoryThatCannotBeReadCanBeTriedAgain() = runComposeUiTest {
        val sync = ScriptedSync(status())
        openHistory(sync, SyncException(SyncErrorCode.SYNC_SETUP, "x"))
        onNodeWithText("Não foi possível ler o histórico. A sincronização continua funcionando.").assertIsDisplayed()
        sync.failure = null
        onNodeWithTag("history-retry").performClick()
        waitForIdle()
        assertEquals(2, sync.calls.count { it == "history" })
        onNodeWithText("Nenhuma troca com mudanças ainda.").assertIsDisplayed()
    }
}
