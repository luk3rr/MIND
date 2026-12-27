/*
 * Filename: FirstRunScreensTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.SessionMemory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A new installation: nothing remembered and an empty data folder. */
private class Fresh : SessionMemory {
    var place: LastPlace? = null
    val preferences = mutableMapOf<String, String>()

    override fun load() = place

    override fun save(place: LastPlace) {
        this.place = place
    }

    override fun preference(key: String): String? = preferences[key]

    override fun savePreference(key: String, value: String?) {
        if (value == null) preferences.remove(key) else preferences[key] = value
    }
}

@OptIn(ExperimentalTestApi::class)
class FirstRunScreensTest {
    private val folder = ScriptedDataFolder(empty = true)
    private val workspaces = ScriptedWorkspaces(mutableListOf())
    private val core = ScriptedCore(ScriptedStudy(cards(1)), workspaces = workspaces, dataFolder = folder)
    private val sync = ScriptedSync(status(enabled = false, devices = emptyList()))
    private val memory = Fresh()

    private fun ComposeUiTest.start(width: Int = 1000) {
        setContent {
            Box(Modifier.width(width.dp).height(900.dp)) {
                MindApp({ core }, "/data", { NOW }, { 0 }, openSync = { _, _ -> sync }, memory = memory)
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.shows(tag: String) = onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.pair() {
        onNodeWithTag("pair-code").performScrollTo().performTextInput("K7QD-M2PX-9WTF")
        onNodeWithTag("pair-address").performScrollTo().performTextInput("192.168.0.10:47653")
        onNodeWithTag("pair-confirm").performScrollTo().performClick()
        waitForIdle()
    }

    @Test
    fun aNewInstallationOffersBothWaysAndWritesNothingUntilAsked() = runComposeUiTest {
        start()

        onNodeWithTag("welcome-sync").assertIsDisplayed()
        onNodeWithTag("folder-start").assertIsDisplayed()
        assertTrue(!shows("welcome-folder"))
        assertEquals(0, folder.started)
    }

    @Test
    fun synchronizingFromTheWelcomeMakesTheFolderAndPairsWithoutAWorkspace() = runComposeUiTest {
        start()

        click("welcome-sync")
        assertEquals(1, folder.started)
        assertTrue("enabled:true" in sync.calls)
        assertTrue(!shows("pair-repeats"))
        assertTrue(!shows("invite-code"))

        pair()
        waitUntil(timeoutMillis = 5_000) { "syncNow:tablet" in sync.calls }
        onNodeWithTag("connect-notice").assertIsDisplayed()
        assertTrue(workspaces.rows.isEmpty())
    }

    @Test
    fun leavingWithoutPairingTurnsSynchronizationOffAgain() = runComposeUiTest {
        start()
        click("welcome-sync")

        click("back-from-devices")

        waitUntil(timeoutMillis = 5_000) { "enabled:false" in sync.calls }
        assertTrue(memory.preferences.keys.none { it.startsWith("connecting") })
        onNodeWithTag("empty-sync").assertIsDisplayed()
    }

    @Test
    fun theEmptyListOffersToSynchronizeToo() = runComposeUiTest {
        start()
        click("folder-start")

        click("empty-sync")

        onNodeWithTag("pair-confirm").assertExists()
    }

    @Test
    fun aDeviceWithoutANetworkSaysSo() = runComposeUiTest {
        start()

        click("welcome-sync")

        onNodeWithTag("connect-offline").assertIsDisplayed()
        onNodeWithTag("nearby-none").assertExists()
    }

    @Test
    fun everyButtonOfTheListKeepsItsSizeOnANarrowScreen() = runComposeUiTest {
        workspaces.rows += WorkspaceInfo(1, "Biologia", "2026-03-10T15:00:00.000Z")
        folder.empty = false
        memory.place = LastPlace("/data", null, com.luk3rr.mind.ui.app.Section.HOJE)
        start(width = 800)

        for (tag in listOf("workspace-new", "open-devices")) {
            val bounds = onNodeWithTag(tag).performScrollTo().getBoundsInRoot()
            assertTrue(bounds.width > 80.dp, "$tag is ${bounds.width} wide")
            assertTrue(bounds.height < 60.dp, "$tag is ${bounds.height} tall")
        }
    }
}
