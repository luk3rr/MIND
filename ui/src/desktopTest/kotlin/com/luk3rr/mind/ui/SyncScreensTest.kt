/*
 * Filename: SyncScreensTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions")

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.sync.DeviceOutcome
import com.luk3rr.mind.core.sync.DeviceView
import com.luk3rr.mind.core.sync.LastExchange
import com.luk3rr.mind.core.sync.LiveState
import com.luk3rr.mind.core.sync.NearbyView
import com.luk3rr.mind.core.sync.PairedDevice
import com.luk3rr.mind.core.sync.PairingInvite
import com.luk3rr.mind.core.sync.PairingOffer
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.SyncAction
import com.luk3rr.mind.core.sync.SyncApi
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.SyncHistory
import com.luk3rr.mind.core.sync.SyncProblem
import com.luk3rr.mind.core.sync.SyncStatus
import com.luk3rr.mind.core.sync.WorkspaceOutcome
import com.luk3rr.mind.core.sync.toText
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val FINGERPRINT = "9a4c71be02d8f3a1e5b6c7d8e9f0a1b2c3d4e5f60718293a4b5c6d7e8f901234"
internal val OFFER = PairingOffer(
    "192.168.0.10:47653",
    FINGERPRINT,
    "c2VjcmV0LW9uY2UtdXNlLTAx",
    "dev-a",
    "PC-sala",
    NOW + 120_000,
)
internal fun device(online: Boolean = true, problem: SyncProblem? = null) = DeviceView(
    deviceId = "tablet",
    name = "Tablet-Lucas",
    online = online,
    lastSyncAtMs = NOW,
    problem = problem,
)

internal fun status(
    enabled: Boolean = true,
    devices: List<DeviceView> = listOf(device()),
    last: LastExchange? = null,
    nearby: List<NearbyView> = emptyList(),
) = SyncStatus(enabled, "PC-sala", if (enabled) 47653 else null, devices, nearby, last)

/** A synchronization that answers from a script and remembers what it was asked. */
internal class ScriptedSync(initial: SyncStatus) : SyncApi {
    val flow = MutableStateFlow(initial)
    val calls = mutableListOf<String>()
    var failure: SyncException? = null
    var outcomes =
        listOf(
            DeviceOutcome("tablet", "Tablet-Lucas", listOf(WorkspaceOutcome("sync-1", "Biologia", SyncAction.PULLED))),
        )

    override val status: StateFlow<SyncStatus> = flow

    /** The queue of originals, as the test sets it. */
    val queue = MutableStateFlow(com.luk3rr.mind.core.sync.FilesStatus())
    override val files: StateFlow<com.luk3rr.mind.core.sync.FilesStatus> = queue

    override suspend fun fetchOriginal(workspaceId: Int, materialId: Int) = note("fetch:$workspaceId:$materialId")

    /** What the exchanges changed, as the test says. */
    val changes = kotlinx.coroutines.flow.MutableSharedFlow<com.luk3rr.mind.core.sync.DataChanged>(
        extraBufferCapacity = 8,
    )
    override val dataChanged: kotlinx.coroutines.flow.Flow<com.luk3rr.mind.core.sync.DataChanged> get() = changes

    private fun note(call: String) {
        calls += call
        failure?.let { throw it }
    }

    override suspend fun start() = note("start")

    override suspend fun stop() {
        calls += "stop"
    }

    override suspend fun setEnabled(on: Boolean) {
        note("enabled:$on")
        flow.value = flow.value.copy(enabled = on, port = if (on) 47653 else null)
    }

    override suspend fun setPaused(on: Boolean) {
        note("paused:$on")
        flow.value = flow.value.copy(live = if (on) LiveState.PAUSED else LiveState.LIVE)
    }

    override suspend fun offerPairing(): PairingInvite {
        note("offer")
        return PairingInvite("K7QD-M2PX-9WTF", "192.168.0.10:47653", OFFER.toText(), OFFER.expiresAtMs)
    }

    override suspend fun pair(offerOrCode: String, address: PeerAddress?): PairedDevice {
        note("pair:$offerOrCode:${address?.host}:${address?.port}")
        return PairedDevice("tablet", "Tablet-Lucas", FINGERPRINT)
    }

    override suspend fun forget(deviceId: String) {
        note("forget:$deviceId")
        flow.value = flow.value.copy(devices = emptyList())
    }

    override suspend fun syncIdOf(workspaceId: Int): String {
        note("syncIdOf:$workspaceId")
        return "sync-new"
    }

    override suspend fun syncNow(deviceId: String?): List<DeviceOutcome> {
        note("syncNow:$deviceId")
        return outcomes
    }

    var past = SyncHistory(NOW, emptyList())

    override suspend fun history(): SyncHistory {
        note("history")
        return past
    }

    /** What the list of lost versions answers. */
    var lostNow = com.luk3rr.mind.core.sync.LostList(NOW, emptyList())

    override suspend fun lostVersions(workspaceId: Int?): com.luk3rr.mind.core.sync.LostList {
        note("lost:$workspaceId")
        return lostNow
    }

    /** What bringing a lost version back answers. */
    var restoration: com.luk3rr.mind.core.sync.Restoration = com.luk3rr.mind.core.sync.Restoration.Done

    override suspend fun restoreVersion(
        workspaceId: Int?,
        version: com.luk3rr.mind.core.sync.LostVersion,
    ): com.luk3rr.mind.core.sync.Restoration {
        note("restore:$workspaceId:${version.key}")
        return restoration
    }

    override suspend fun setAddress(deviceId: String, host: String, port: Int) = note("address:$deviceId:$host:$port")
}

@OptIn(ExperimentalTestApi::class)
class SyncScreensTest {
    private fun androidx.compose.ui.test.ComposeUiTest.open(
        sync: ScriptedSync?,
        scan: (suspend () -> String?)? = null,
    ) {
        show(ScriptedCore(ScriptedStudy(cards(1))), sync = sync, scanQr = scan)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.goToDevices() {
        goTo(Section.DISPOSITIVOS)
        waitForIdle()
    }

    @Test
    fun theMenuHasDevicesOnlyWhenTheAppCanSynchronize() = runComposeUiTest {
        open(null)
        assertEquals(0, onAllNodesWithTextCount("Dispositivos"))
    }

    private fun androidx.compose.ui.test.ComposeUiTest.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size

    @Test
    fun devicesCanBeReachedFromTheListOfWorkspacesToo() = runComposeUiTest {
        val sync = ScriptedSync(status())
        setContent {
            com.luk3rr.mind.ui.app.MindApp(
                { ScriptedCore(ScriptedStudy(cards(1))) },
                "/data",
                { NOW },
                { 0 },
                openSync = { _, _ -> sync },
            )
        }
        onNodeWithText("Abrir").performClick()
        onNodeWithTag("open-devices").performClick()
        waitForIdle()
        onNodeWithTag("sync-pair-new").assertIsDisplayed()
        onNodeWithTag("back-from-devices").performClick()
        waitForIdle()
        onNodeWithTag("workspace-new").assertIsDisplayed()
    }

    @Test
    fun withSynchronizationOffNothingIsOpenAndThePersonCanTurnItOn() = runComposeUiTest {
        val sync = ScriptedSync(status(enabled = false, devices = emptyList()))
        open(sync)
        goToDevices()
        onNodeWithTag("sync-off").assertIsDisplayed()
        onNodeWithTag("sync-enable").performClick()
        waitForIdle()
        assertTrue("enabled:true" in sync.calls)
        onNodeWithTag("sync-no-devices").assertIsDisplayed()
    }

    @Test
    fun aPairedDeviceSaysEverythingGoesToItWithNothingToChoose() = runComposeUiTest {
        val sync = ScriptedSync(status())
        open(sync)
        goToDevices()
        onNodeWithText("Tablet-Lucas").assertIsDisplayed()
        onNodeWithTag("device-shares-all-tablet").performScrollTo().assertIsDisplayed()
        assertTrue(onAllNodes(hasTestTag("link-tablet-1")).fetchSemanticsNodes().isEmpty())
        assertTrue(onAllNodes(hasTestTag("receive-sync-9")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun syncNowTellsWhatCameIn() = runComposeUiTest {
        val sync = ScriptedSync(status())
        open(sync)
        goToDevices()
        onNodeWithTag("sync-now-tablet").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Recebido de Tablet-Lucas: Biologia.").assertIsDisplayed()
    }

    @Test
    fun aFailureIsSaidInPlainWords() = runComposeUiTest {
        val sync = ScriptedSync(status())
        open(sync)
        goToDevices()
        sync.failure = SyncException(SyncErrorCode.SCHEMA_NEWER, "x")
        onNodeWithTag("sync-now-tablet").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText(
            "O outro aparelho tem uma versão do MIND mais nova que esta. Atualize este app para sincronizar.",
        )
            .assertIsDisplayed()
    }

    @Test
    fun forgettingAsksFirst() = runComposeUiTest {
        val sync = ScriptedSync(status())
        open(sync)
        goToDevices()
        onNodeWithTag("forget-tablet").performScrollTo().performClick()
        assertTrue(sync.calls.none { it.startsWith("forget") })
        onNodeWithTag("forget-confirm").performClick()
        waitForIdle()
        assertTrue("forget:tablet" in sync.calls)
    }

    @Test
    fun escClosesTheQuestionAboutForgetting() = runComposeUiTest {
        open(ScriptedSync(status()))
        goToDevices()
        onNodeWithTag("forget-tablet").performScrollTo().performClick()
        escCloses("forget-confirm")
    }

    @Test
    fun anOfflineDeviceCanGetAnAddressByHand() = runComposeUiTest {
        val sync = ScriptedSync(status(devices = listOf(device(online = false))))
        open(sync)
        goToDevices()
        onNodeWithTag("address-host-tablet").performScrollTo().performTextReplacement("192.168.0.12")
        onNodeWithTag("address-port-tablet").performTextReplacement("47653")
        onNodeWithTag("address-save-tablet").performClick()
        waitForIdle()
        assertTrue("address:tablet:192.168.0.12:47653" in sync.calls)
    }

    @Test
    fun pairingShowsAShortCodeTheAddressAndTheQrCode() = runComposeUiTest {
        val sync = ScriptedSync(status(devices = emptyList()))
        open(sync)
        goToDevices()
        onNodeWithTag("sync-pair-new").performClick()
        waitForIdle()
        onNodeWithTag("invite-code").assertIsDisplayed()
        onNodeWithText("K7QD-M2PX-9WTF").assertIsDisplayed()
        onNodeWithText("Endereço: 192.168.0.10:47653").assertIsDisplayed()
        onNodeWithTag("qr-code").assertIsDisplayed()
    }

    @Test
    fun theNewDeviceTypesTheCodeAndTheAddress() = runComposeUiTest {
        val sync = ScriptedSync(status(devices = emptyList()))
        open(sync)
        goToDevices()
        onNodeWithTag("sync-pair-new").performClick()
        onNodeWithTag("pair-code").performScrollTo().performTextReplacement("k7qd-m2px-9wtf")
        onNodeWithTag("pair-address").performScrollTo().performTextReplacement("192.168.0.10:47653")
        onNodeWithTag("pair-confirm").performScrollTo().performClick()
        waitForIdle()
        assertTrue("pair:k7qd-m2px-9wtf:192.168.0.10:47653" in sync.calls)
        onNodeWithText("Pareado com Tablet-Lucas. Os workspaces vão e voltam sozinhos.").assertIsDisplayed()
    }

    @Test
    fun aNearbyDeviceFillsTheAddress() = runComposeUiTest {
        val nearby = listOf(NearbyView("tablet", "Tablet-Lucas", PeerAddress("192.168.0.12", 47001)))
        val sync = ScriptedSync(status(devices = emptyList(), nearby = nearby))
        open(sync)
        goToDevices()
        onNodeWithTag("sync-pair-new").performClick()
        onNodeWithTag("nearby-tablet").performScrollTo().performClick()
        onNodeWithTag("pair-code").performScrollTo().performTextReplacement("K7QDM2PX9WTF")
        onNodeWithTag("pair-confirm").performScrollTo().performClick()
        waitForIdle()
        assertTrue("pair:K7QDM2PX9WTF:192.168.0.12:47001" in sync.calls)
    }

    @Test
    fun aMistypedAddressIsExplainedBeforeAnythingIsSent() = runComposeUiTest {
        val sync = ScriptedSync(status(devices = emptyList()))
        open(sync)
        goToDevices()
        onNodeWithTag("sync-pair-new").performClick()
        onNodeWithTag("pair-code").performScrollTo().performTextReplacement("K7QDM2PX9WTF")
        onNodeWithTag("pair-address").performScrollTo().performTextReplacement("192.168.0.10")
        onNodeWithTag("pair-confirm").performScrollTo().performClick()
        waitForIdle()
        assertTrue(sync.calls.none { it.startsWith("pair") })
        onNodeWithText(
            "O código ou o endereço não é válido. O código tem 12 letras e números; " +
                "o endereço é assim: 192.168.0.10:47653.",
        )
            .assertIsDisplayed()
    }

    @Test
    fun aRefusedCodeIsExplained() = runComposeUiTest {
        val sync = ScriptedSync(status(devices = emptyList()))
        open(sync)
        goToDevices()
        onNodeWithTag("sync-pair-new").performClick()
        waitForIdle()
        sync.failure = SyncException(SyncErrorCode.PAIR_REFUSED, "x")
        onNodeWithTag("pair-code").performScrollTo().performTextReplacement("AAAABBBBCCCC")
        onNodeWithTag("pair-address").performScrollTo().performTextReplacement("192.168.0.10:47653")
        onNodeWithTag("pair-confirm").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText(
            "O aparelho recusou o pareamento. Confira o código: ele vale por 2 minutos e só pode ser usado uma vez.",
        )
            .assertIsDisplayed()
    }

    @Test
    fun theCameraButtonExistsOnlyWhereTheAppCanScan() = runComposeUiTest {
        var scanned = 0
        val sync = ScriptedSync(status(devices = emptyList()))
        open(sync) {
            scanned++
            OFFER.toText()
        }
        goToDevices()
        onNodeWithTag("sync-pair-new").performClick()
        onNodeWithTag("scan-qr").performScrollTo().performClick()
        waitForIdle()
        assertEquals(1, scanned)
        assertTrue("pair:${OFFER.toText()}:null:null" in sync.calls)
    }

    @Test
    fun aFailedExchangeIsShownOnTheDeviceAndOnToday() = runComposeUiTest {
        val problem = SyncProblem("Biologia: o outro aparelho está ocupado", NOW)
        val sync = ScriptedSync(status(devices = listOf(device(problem = problem))))
        open(sync)
        onNodeWithTag("sync-problem-notice").assertIsDisplayed()
        onNodeWithTag("sync-problem-open").performClick()
        waitForIdle()
        onNodeWithTag("device-problem-tablet").performScrollTo().assertIsDisplayed()
        onNodeWithText("A última troca falhou às 15:00: Biologia: o outro aparelho está ocupado").assertIsDisplayed()
    }

    @Test
    fun todayTellsWhatWasSynced() = runComposeUiTest {
        val sync = ScriptedSync(status(last = LastExchange("Tablet-Lucas", NOW, listOf("Biologia"))))
        open(sync)
        onNodeWithTag("sync-notice").assertIsDisplayed()
        onNodeWithTag("sync-notice-open").performClick()
        waitForIdle()
        onNodeWithText("Aparelhos pareados").assertIsDisplayed()
    }

    @Test
    fun aRefusalOfTheWholeDeviceSaysWhy() = runComposeUiTest {
        val sync = ScriptedSync(status())
        val why = "Os relógios dos dois aparelhos diferem em mais de 5 minutos. Confira a data e a hora nos dois"
        sync.outcomes = listOf(DeviceOutcome("tablet", "Tablet-Lucas", emptyList(), why, SyncErrorCode.CLOCK_SKEW))
        open(sync)
        goToDevices()
        onNodeWithTag("sync-now-tablet").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Tablet-Lucas: $why.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theScreenShowsWhereThisDeviceIsAndWhereTheOtherOneWasLastReached() = runComposeUiTest {
        val known = device(online = false).copy(address = PeerAddress("192.168.0.13", 47653))
        open(ScriptedSync(status(devices = listOf(known)).copy(address = PeerAddress("192.168.0.2", 47653))))
        goToDevices()
        onNodeWithText("Endereço deste aparelho: IP 192.168.0.2 · porta 47653").assertIsDisplayed()
        onNodeWithTag("address-host-tablet").assertTextContains("192.168.0.13")
        onNodeWithTag("address-port-tablet").assertTextContains("47653")
    }
}
