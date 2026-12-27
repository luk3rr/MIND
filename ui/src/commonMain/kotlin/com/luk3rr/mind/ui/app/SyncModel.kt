/*
 * Filename: SyncModel.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.sync.DeviceOutcome
import com.luk3rr.mind.core.sync.EXPLAINED_REFUSALS
import com.luk3rr.mind.core.sync.LostList
import com.luk3rr.mind.core.sync.LostVersion
import com.luk3rr.mind.core.sync.PairedDevice
import com.luk3rr.mind.core.sync.PairingInvite
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.PeerUnreachableException
import com.luk3rr.mind.core.sync.Restoration
import com.luk3rr.mind.core.sync.RestoreRefusal
import com.luk3rr.mind.core.sync.SyncAction
import com.luk3rr.mind.core.sync.SyncApi
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.SyncHistory
import com.luk3rr.mind.core.sync.SyncStatus
import com.luk3rr.mind.core.sync.unreachableText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow

/** Which screen of synchronization is showing. */
sealed interface SyncView {
    data object Devices : SyncView

    data object Pair : SyncView

    /** Only the side of a new device: what a fresh installation shows to get the data of another one. */
    data object Connect : SyncView

    data object History : SyncView

    data object Lost : SyncView
}

/** What the screen of the history has read. */
sealed interface HistoryState {
    data object Loading : HistoryState

    data object Failed : HistoryState

    data class Read(val history: SyncHistory) : HistoryState
}

/** What the screen of lost versions has read. */
sealed interface LostState {
    data object Loading : LostState

    data object Failed : LostState

    data class Read(val list: LostList) : LostState
}

/** What a failure of synchronization says to the person, in plain words. */
internal fun syncMessage(error: Throwable): String =
    if (error is PeerUnreachableException) unreachableText(error.why) else refusedMessage(error)

private fun refusedMessage(error: Throwable): String = when ((error as? SyncException)?.code) {
    SyncErrorCode.OFFER_INVALID ->
        "O código ou o endereço não é válido. O código tem 12 letras e números; o endereço é assim: 192.168.0.10:47653."

    SyncErrorCode.OFFER_EXPIRED -> "O código de pareamento venceu. Gere outro no aparelho antigo."

    SyncErrorCode.PAIR_REFUSED ->
        "O aparelho recusou o pareamento. Confira o código: ele vale por 2 minutos e só pode ser usado uma vez."

    SyncErrorCode.SCHEMA_NEWER ->
        "O outro aparelho tem uma versão do MIND mais nova que esta. Atualize este app para sincronizar."

    SyncErrorCode.WRITER_ACTIVE -> "Outro programa está gravando neste workspace. Feche-o e tente de novo."

    SyncErrorCode.FOLDER_NOT_CLAIMED -> "A gravação ainda não foi liberada nesta pasta. Libere-a antes de sincronizar."

    SyncErrorCode.SYNC_SETUP -> "Ligue a sincronização e conecte-se a uma rede antes de gerar o código."

    null ->
        "Não foi possível conectar ao aparelho. Confira se os dois apps estão abertos na mesma rede; nada foi alterado."

    else -> "A sincronização falhou (${error.message}). Nada foi alterado."
}

/** `192.168.0.10:47653` as an address; anything else is a mistake of the person. */
internal fun parseAddress(text: String): PeerAddress {
    val port = text.substringAfterLast(':', "").toIntOrNull()
    val host = text.substringBeforeLast(':', "")
    if (host.isEmpty() || port == null ||
        port !in 1..MAX_PORT
    ) {
        throw SyncException(SyncErrorCode.OFFER_INVALID, "address")
    }
    return PeerAddress(host, port)
}

private const val MAX_PORT = 65_535

private fun unexchanged(outcome: DeviceOutcome) = if (outcome.refusal in EXPLAINED_REFUSALS) {
    "${outcome.name}: ${outcome.problem?.trimEnd('.')}."
} else {
    "${outcome.name}: aparelho não encontrado na rede."
}

/** The words for what an exchange did with each workspace. */
internal fun outcomeText(outcome: DeviceOutcome): String {
    if (outcome.problem != null) return unexchanged(outcome)
    val changed = outcome.workspaces.filter { it.action == SyncAction.PULLED }.map { it.name }
    val sent = outcome.workspaces.count { it.action == SyncAction.ASKED_PEER }
    val failed = outcome.workspaces.firstOrNull { it.action == SyncAction.FAILED }
    val deleted = outcome.workspaces.filter { it.action == SyncAction.DELETED }.map { it.name }
    return when {
        failed != null -> "${failed.name}: ${failed.message ?: "falhou"}."

        deleted.isNotEmpty() ->
            "Apagado em ${outcome.name} e aqui também (com backup): ${deleted.joinToString()}."

        changed.isNotEmpty() -> "Recebido de ${outcome.name}: ${changed.joinToString()}."

        sent > 0 -> "${outcome.name} vai buscar as suas mudanças."

        else -> "Tudo igual com ${outcome.name}."
    }
}

/** The state of the screens of synchronization over [api]. */
@Suppress("TooManyFunctions") // one function per thing the screens ask for
class SyncModel(val api: SyncApi) {
    val status: StateFlow<SyncStatus> get() = api.status
    var view: SyncView by mutableStateOf(SyncView.Devices)
        private set
    var message: String? by mutableStateOf(null)
        private set
    var failed by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var invite: PairingInvite? by mutableStateOf(null)
        private set
    var history: HistoryState by mutableStateOf(HistoryState.Loading)
        private set

    var lost: LostState by mutableStateOf(LostState.Loading)
        private set
    private var lostFor: Int? = null

    /** Lists the versions that lost to another device's, for the workspace [workspaceId] and what is shared. */
    suspend fun openLost(workspaceId: Int? = lostFor) {
        lostFor = workspaceId
        view = SyncView.Lost
        lost = LostState.Loading
        lost = try {
            LostState.Read(api.lostVersions(workspaceId))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            LostState.Failed
        }
    }

    /**
     * Brings [version] back. The list is read again afterwards, since what was restored is not a lost version any more
     * and what is in the way may have left it. `null` when it could not even be tried; nothing was changed then.
     */
    suspend fun restore(version: LostVersion): Restoration? {
        val result = try {
            api.restoreVersion(lostFor, version)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            return null
        }
        if (result == Restoration.Done || result == Restoration.Refused(RestoreRefusal.GONE)) openLost()
        return result
    }

    suspend fun openHistory() {
        view = SyncView.History
        history = HistoryState.Loading
        history = try {
            HistoryState.Read(api.history())
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            HistoryState.Failed
        }
    }

    private suspend fun attempt(block: suspend () -> String?) {
        busy = true
        try {
            message = block()
            failed = false
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            message = syncMessage(error)
            failed = true
        } finally {
            busy = false
        }
    }

    suspend fun setEnabled(on: Boolean) = attempt {
        api.setEnabled(on)
        null
    }

    /** Stops, or lets go on, everything the synchronization does by itself; the button of each device still works. */
    suspend fun setPaused(on: Boolean) = attempt {
        api.setPaused(on)
        null
    }

    suspend fun showPairing() {
        invite = null
        attempt {
            invite = api.offerPairing()
            view = SyncView.Pair
            null
        }
    }

    /** Pairs with the text of a QR code, or with a typed code and the `host:port` where the other device listens. */
    suspend fun pair(codeOrOffer: String, address: String = "") = attempt {
        val where = address.trim().takeIf { it.isNotEmpty() }?.let(::parseAddress)
        val device = api.pair(codeOrOffer.trim(), where)
        if (view == SyncView.Connect) onConnected?.invoke(device) else view = SyncView.Devices
        "Pareado com ${device.name}. Os workspaces vão e voltam sozinhos."
    }

    /** What happens once a device paired from the screen of [SyncView.Connect]. */
    var onConnected: ((PairedDevice) -> Unit)? = null

    fun openConnect() {
        view = SyncView.Connect
        message = null
        failed = false
    }

    suspend fun forget(deviceId: String) = attempt {
        api.forget(deviceId)
        "Aparelho esquecido."
    }

    suspend fun syncNow(deviceId: String?) = attempt {
        api.syncNow(deviceId).joinToString(" ") { outcomeText(it) }.ifEmpty { "Nenhum aparelho pareado." }
    }

    suspend fun addAddress(deviceId: String, host: String, port: String) = attempt {
        api.setAddress(deviceId, host.trim(), port.trim().toInt())
        "Endereço guardado."
    }

    fun back() {
        view = SyncView.Devices
        invite = null
    }
}
