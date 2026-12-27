/*
 * Filename: FirstConnect.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.sync.DeviceOutcome
import com.luk3rr.mind.core.sync.PairedDevice
import com.luk3rr.mind.core.sync.SyncAction
import com.luk3rr.mind.core.sync.SyncApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val TURNED_ON = "connecting"

/** What the list of workspaces says about the device just paired; [failed] when nothing could be received. */
data class ConnectNotice(val text: String, val failed: Boolean = false)

/**
 * The way a new device gets the data of another one. Opening it turns synchronization on; leaving it without having
 * paired turns it off again, also when the app was closed in the middle (the preference of [memory] remembers).
 */
class FirstConnect(
    private val memory: SessionMemory?,
    private val background: CoroutineScope,
    private val refresh: suspend () -> Unit,
) {
    var notice: ConnectNotice? by mutableStateOf(null)
        private set

    fun clearNotice() {
        notice = null
    }

    suspend fun open(model: SyncModel, dataDir: String) {
        notice = null
        val turnOn = !model.status.value.enabled
        if (turnOn) memory?.savePreference(key(dataDir), "1")
        model.openConnect()
        if (turnOn) model.setEnabled(true)
    }

    /** Turns off what [open] turned on and was never used, and forgets about it. */
    suspend fun settle(api: SyncApi, dataDir: String) {
        if (memory?.preference(key(dataDir)) == null) return
        memory.savePreference(key(dataDir), null)
        if (api.status.value.devices.isEmpty()) api.setEnabled(false)
    }

    /** Paired: the first exchange is asked for right away, and the list says how it went. */
    fun connected(model: SyncModel, device: PairedDevice) {
        model.back()
        notice = ConnectNotice("Pareado com ${device.name}. Recebendo os workspaces...")
        background.launch {
            notice = try {
                received(device, model.api.syncNow(device.deviceId))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                ConnectNotice("Pareado com ${device.name}. ${syncMessage(error)}", failed = true)
            }
            refresh()
        }
    }

    private fun received(device: PairedDevice, outcomes: List<DeviceOutcome>): ConnectNotice {
        val outcome = outcomes.firstOrNull() ?: return ConnectNotice("Pareado com ${device.name}.")
        val broken = outcome.problem != null || outcome.workspaces.any { it.action == SyncAction.FAILED }
        return if (broken) {
            ConnectNotice("Pareado, mas faltou receber. ${outcomeText(outcome)}", failed = true)
        } else {
            ConnectNotice("Pareado com ${device.name}. Os workspaces dele chegam aqui sozinhos.")
        }
    }

    private fun key(dataDir: String) = "$TURNED_ON#$dataDir"
}
