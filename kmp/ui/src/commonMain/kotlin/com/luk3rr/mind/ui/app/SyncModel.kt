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
import com.luk3rr.mind.core.sync.KeepVersion
import com.luk3rr.mind.core.sync.PairingInvite
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.PendingConflict
import com.luk3rr.mind.core.sync.SyncAction
import com.luk3rr.mind.core.sync.SyncApi
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.SyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow

/** Which screen of synchronization is showing. */
sealed interface SyncView {
    data object Devices : SyncView

    data object Pair : SyncView

    data class Conflict(val conflict: PendingConflict) : SyncView
}

/** What a failure of synchronization says to the person, in plain words. */
internal fun syncMessage(error: Throwable): String = when ((error as? SyncException)?.code) {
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

/** The words for what an exchange did with each workspace. */
internal fun outcomeText(outcome: DeviceOutcome): String {
    if (outcome.problem != null) return "${outcome.name}: aparelho não encontrado na rede."
    val changed = outcome.workspaces.filter { it.action == SyncAction.PULLED }.map { it.name }
    val sent = outcome.workspaces.count { it.action == SyncAction.ASKED_PEER }
    val conflicts = outcome.workspaces.count { it.action == SyncAction.CONFLICT }
    val failed = outcome.workspaces.firstOrNull { it.action == SyncAction.FAILED }
    return when {
        failed != null -> "${failed.name}: ${failed.message ?: "falhou"}."
        conflicts > 0 -> "$conflicts workspace(s) mudaram nos dois aparelhos: escolha qual versão manter."
        changed.isNotEmpty() -> "Recebido de ${outcome.name}: ${changed.joinToString()}."
        sent > 0 -> "${outcome.name} vai buscar as suas mudanças."
        else -> "Tudo igual com ${outcome.name}."
    }
}

/** The state of the screens of synchronization over [api]. */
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
        view = SyncView.Devices
        "Pareado com ${device.name}. Escolha os workspaces que vão para ele."
    }

    suspend fun forget(deviceId: String) = attempt {
        api.forget(deviceId)
        "Aparelho esquecido."
    }

    suspend fun link(deviceId: String, workspaceId: Int?, syncId: String?, linked: Boolean) = attempt {
        val id = syncId ?: api.syncIdOf(checkNotNull(workspaceId))
        api.link(deviceId, id, linked)
        null
    }

    suspend fun syncNow(deviceId: String?) = attempt {
        api.syncNow(deviceId).joinToString(" ") { outcomeText(it) }.ifEmpty { "Nenhum aparelho pareado." }
    }

    suspend fun addAddress(deviceId: String, host: String, port: String) = attempt {
        api.setAddress(deviceId, host.trim(), port.trim().toInt())
        "Endereço guardado."
    }

    suspend fun resolve(conflict: PendingConflict, keep: KeepVersion) = attempt {
        api.resolve(conflict.deviceId, conflict.syncId, keep)
        view = SyncView.Devices
        "Pronto: a versão escolhida foi mantida e a outra ficou como cópia de segurança."
    }

    fun openConflict(conflict: PendingConflict) {
        view = SyncView.Conflict(conflict)
    }

    fun back() {
        view = SyncView.Devices
        invite = null
    }
}
