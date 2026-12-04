/*
 * Filename: SyncScreensTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions")

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.sync.DeviceOutcome
import com.luk3rr.mind.core.sync.DeviceView
import com.luk3rr.mind.core.sync.KeepVersion
import com.luk3rr.mind.core.sync.LastExchange
import com.luk3rr.mind.core.sync.LinkView
import com.luk3rr.mind.core.sync.NearbyView
import com.luk3rr.mind.core.sync.PairedDevice
import com.luk3rr.mind.core.sync.PairingInvite
import com.luk3rr.mind.core.sync.PairingOffer
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.PendingConflict
import com.luk3rr.mind.core.sync.RemoteView
import com.luk3rr.mind.core.sync.SyncAction
import com.luk3rr.mind.core.sync.SyncApi
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.SyncProblem
import com.luk3rr.mind.core.sync.SyncStatus
import com.luk3rr.mind.core.sync.SyncSummary
import com.luk3rr.mind.core.sync.VersionVector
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
internal val CONFLICT = PendingConflict(
    "tablet",
    "sync-1",
    "Biologia",
    VersionVector(mapOf("pc" to 4L, "tablet" to 1L)),
    VersionVector(mapOf("pc" to 3L, "tablet" to 2L)),
    NOW,
)

internal fun device(
    online: Boolean = true,
    linked: Boolean = false,
    syncId: String? = "sync-1",
    problem: SyncProblem? = null,
) = DeviceView(
    deviceId = "tablet",
    name = "Tablet-Lucas",
    online = online,
    lastSyncAtMs = NOW,
    problem = problem,
    workspaces = listOf(LinkView(1, "Biologia", syncId, linked)),
    available = listOf(RemoteView("sync-9", "Direito", false)),
)

internal fun status(
    enabled: Boolean = true,
    devices: List<DeviceView> = listOf(device()),
    conflicts: List<PendingConflict> = emptyList(),
    last: LastExchange? = null,
    nearby: List<NearbyView> = emptyList(),
) = SyncStatus(enabled, "PC-sala", if (enabled) 47653 else null, devices, nearby, conflicts, last)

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

    private fun note(call: String) {
        calls += call
        failure?.let { throw it }
    }

    override suspend fun start() = note("start")

    override suspend fun stop() = note("stop")

    override suspend fun setEnabled(on: Boolean) {
        note("enabled:$on")
        flow.value = flow.value.copy(enabled = on, port = if (on) 47653 else null)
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

    override suspend fun link(deviceId: String, syncId: String, linked: Boolean) =
        note("link:$deviceId:$syncId:$linked")

    override suspend fun syncNow(deviceId: String?): List<DeviceOutcome> {
        note("syncNow:$deviceId")
        return outcomes
    }

    override suspend fun setAddress(deviceId: String, host: String, port: Int) = note("address:$deviceId:$host:$port")

    override suspend fun resolve(deviceId: String, syncId: String, keep: KeepVersion) =
        note("resolve:$deviceId:$syncId:$keep")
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
    fun aPairedDeviceShowsWhatGoesToItAndWhatItOffers() = runComposeUiTest {
        val sync = ScriptedSync(status())
        open(sync)
        goToDevices()
        onNodeWithText("Tablet-Lucas").assertIsDisplayed()
        onNodeWithTag("link-tablet-1").performScrollTo().performClick()
        onNodeWithTag("receive-sync-9").performScrollTo().performClick()
        waitForIdle()
        assertEquals(
            listOf("link:tablet:sync-1:true", "link:tablet:sync-9:true"),
            sync.calls.filter {
                it.startsWith("link")
            },
        )
    }

    @Test
    fun aWorkspaceThatWasNeverSharedGetsItsIdFirst() = runComposeUiTest {
        val sync = ScriptedSync(status(devices = listOf(device(syncId = null))))
        open(sync)
        goToDevices()
        onNodeWithTag("link-tablet-1").performScrollTo().performClick()
        waitForIdle()
        assertTrue("syncIdOf:1" in sync.calls && "link:tablet:sync-new:true" in sync.calls)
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
        onNodeWithText("Pareado com Tablet-Lucas. Escolha os workspaces que vão para ele.").assertIsDisplayed()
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
    fun aConflictIsResolvedByChoosingAVersion() = runComposeUiTest {
        val sync = ScriptedSync(status(conflicts = listOf(CONFLICT)))
        open(sync)
        goToDevices()
        onNodeWithTag("conflict-open-sync-1").performScrollTo().performClick()
        onNodeWithText("Conflito em \"Biologia\"").assertIsDisplayed()
        onNodeWithTag("keep-remote").performScrollTo().performClick()
        waitForIdle()
        assertTrue("resolve:tablet:sync-1:REMOTE" in sync.calls)
    }

    @Test
    fun decidingLaterChangesNothing() = runComposeUiTest {
        val sync = ScriptedSync(status(conflicts = listOf(CONFLICT)))
        open(sync)
        goToDevices()
        onNodeWithTag("conflict-open-sync-1").performScrollTo().performClick()
        onNodeWithTag("conflict-later").performScrollTo().performClick()
        waitForIdle()
        assertTrue(sync.calls.none { it.startsWith("resolve") })
        onNodeWithTag("sync-pair-new").assertIsDisplayed()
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
    fun theConflictShowsWhatEachSideHolds() = runComposeUiTest {
        val withCounts = CONFLICT.copy(
            localSummary = SyncSummary(120, 30, 340),
            remoteSummary = SyncSummary(118, 30, 352),
        )
        val sync = ScriptedSync(status(conflicts = listOf(withCounts)))
        open(sync)
        goToDevices()
        onNodeWithTag("conflict-open-sync-1").performScrollTo().performClick()
        onNodeWithText("120 cards · 30 questões · 340 tentativas").assertIsDisplayed()
        onNodeWithText("118 cards · 30 questões · 352 tentativas").assertIsDisplayed()
    }

    @Test
    fun todayTellsWhatWasSyncedAndWhatWaitsForAChoice() = runComposeUiTest {
        val sync =
            ScriptedSync(
                status(conflicts = listOf(CONFLICT), last = LastExchange("Tablet-Lucas", NOW, listOf("Biologia"))),
            )
        open(sync)
        onNodeWithTag("sync-notice").assertIsDisplayed()
        onNodeWithTag("sync-conflict-notice").assertIsDisplayed()
        onNodeWithTag("sync-conflict-open").performClick()
        waitForIdle()
        onNodeWithText("Aparelhos pareados").assertIsDisplayed()
    }
}
