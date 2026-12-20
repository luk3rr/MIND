/*
 * Filename: McpSettingsTest.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.mcp.McpControl
import com.luk3rr.mind.core.mcp.McpLogEntry
import com.luk3rr.mind.core.mcp.McpState
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A server that only keeps what the screen asked of it. */
private class FakeMcp(initial: McpState = McpState(token = "tok-1")) : McpControl {
    val mutable = MutableStateFlow(initial)
    override val state: StateFlow<McpState> = mutable
    val attached = mutableListOf<CoreApi?>()
    val writes = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changes: kotlinx.coroutines.flow.Flow<Unit> = writes
    var tokens = 1

    override fun setEnabled(on: Boolean) = mutable.update {
        it.copy(enabled = on, running = on, url = if (on) "http://127.0.0.1:47654/mcp" else null)
    }

    override fun setReadOnly(on: Boolean) = mutable.update { it.copy(readOnly = on) }

    override fun newToken() = mutable.update { it.copy(token = "tok-${++tokens}") }

    override fun clearLog() = mutable.update { it.copy(log = emptyList()) }

    override fun attach(core: CoreApi?) {
        attached += core
    }
}

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class McpSettingsTest {
    private fun core() = ScriptedCore(ScriptedStudy(cards(1)))

    private fun ComposeUiTest.open(mcp: McpControl?) {
        show(core(), mcp = mcp)
        goTo(Section.CONFIGURACOES)
        waitForIdle()
    }

    private fun ComposeUiTest.tap(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    @Test
    fun theCardIsOffUntilThePersonTurnsItOnAndThenShowsTheAddressAndTheToken() = runComposeUiTest {
        val mcp = FakeMcp()
        open(mcp)
        onNodeWithTag("mcp-card").performScrollTo().assertIsDisplayed()
        onNodeWithTag("mcp-url").assertDoesNotExist()

        tap("mcp-switch")
        assertEquals(true, mcp.state.value.enabled)
        onNodeWithTag("mcp-url").performScrollTo().assertTextEquals("http://127.0.0.1:47654/mcp")
        onNodeWithTag("mcp-token").assertTextEquals("tok-1")
    }

    @Test
    fun aNewTokenReplacesTheOldOneOnTheScreen() = runComposeUiTest {
        val mcp = FakeMcp(McpState(enabled = true, running = true, url = "http://127.0.0.1:1/mcp", token = "tok-1"))
        open(mcp)
        tap("mcp-new-token")
        onNodeWithTag("mcp-token").performScrollTo().assertTextEquals("tok-2")
    }

    @Test
    fun readOnlyModeIsASwitchOnTheCard() = runComposeUiTest {
        val mcp = FakeMcp(McpState(enabled = true, running = true, url = "http://127.0.0.1:1/mcp", token = "t"))
        open(mcp)
        tap("mcp-readonly")
        assertEquals(true, mcp.state.value.readOnly)
        tap("mcp-readonly")
        assertEquals(false, mcp.state.value.readOnly)
    }

    @Test
    fun theRecordListsTheCallsAndCanBeCleared() = runComposeUiTest {
        val log = listOf(
            McpLogEntry(1_000, "create_item", 1, "ok"),
            McpLogEntry(500, "list_workspaces", null, "ok"),
        )
        val mcp =
            FakeMcp(McpState(enabled = true, running = true, url = "http://127.0.0.1:1/mcp", token = "t", log = log))
        open(mcp)
        onNodeWithText("create_item").performScrollTo().assertIsDisplayed()
        onNodeWithText("list_workspaces").assertExists()
        tap("mcp-log-clear")
        assertEquals(emptyList(), mcp.state.value.log)
        onNodeWithTag("mcp-log-empty").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aProblemOpeningThePortIsShown() = runComposeUiTest {
        val mcp = FakeMcp(McpState(enabled = true, problem = "Não foi possível abrir a porta: ocupada"))
        open(mcp)
        onNodeWithTag("mcp-problem").performScrollTo().assertTextContains("ocupada", substring = true)
    }

    @Test
    fun withoutAServerThereIsNoCard() = runComposeUiTest {
        open(null)
        onNodeWithTag("mcp-card").assertDoesNotExist()
    }

    @Test
    fun whatAnAiClientChangesIsReadAgainByTheScreenOnShow() = runComposeUiTest {
        val study = ScriptedStudy(cards(1))
        val mcp = FakeMcp()
        show(ScriptedCore(study), mcp = mcp)
        val before = study.todayReads
        mcp.writes.tryEmit(Unit)
        waitUntil(timeoutMillis = 5_000) { study.todayReads > before }
        assertTrue(study.todayReads > before)
    }

    @Test
    fun theServerActsOnTheCoreOfTheOpenFolder() = runComposeUiTest {
        val mcp = FakeMcp()
        open(mcp)
        assertNotNull(mcp.attached.lastOrNull())
        assertNull(mcp.attached.firstOrNull())
    }

    @Test
    fun thePlanBoardReadsAgainWhenAnAiClientChangesThePlanning() = runComposeUiTest {
        val planning = ScriptedPlanning("Álgebra" to null)
        val mcp = FakeMcp()
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), mcp = mcp)
        goTo(Section.PLANO)
        waitForIdle()
        assertTrue(onAllNodesWithText("Geometria").fetchSemanticsNodes().isEmpty())
        planning.createSubject("Geometria")
        mcp.writes.tryEmit(Unit)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Geometria").fetchSemanticsNodes().isNotEmpty() }
    }
}
