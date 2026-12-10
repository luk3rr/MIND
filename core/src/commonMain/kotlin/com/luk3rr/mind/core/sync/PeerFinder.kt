/*
 * Filename: PeerFinder.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withTimeoutOrNull

/** How long a failed connection waits for the device to answer a new search of the network. */
internal const val SEARCH_WAIT_MS = 5_000L

private const val SIGHTINGS_BUFFER = 16

/** Why a device could not be connected to. */
enum class Unreachable { NOT_FOUND, NO_ANSWER, NOT_LISTENING, UNVERIFIED }

/** No connection with the device could be opened, so nothing was exchanged. */
class PeerUnreachableException(val why: Unreachable, cause: Throwable? = null) : Exception(why.name, cause)

/** What to tell the person about a device that could not be reached, and what they can do about it. */
fun unreachableText(why: Unreachable): String {
    val what = when (why) {
        Unreachable.NOT_FOUND -> "O aparelho não foi encontrado na rede"
        Unreachable.NO_ANSWER -> "O aparelho não respondeu no último endereço conhecido"
        Unreachable.NOT_LISTENING -> "O aparelho está na rede, mas o MIND não aceitou a conexão"
        Unreachable.UNVERIFIED -> "Não foi possível confirmar que é o aparelho pareado que está nesse endereço"
    }
    return "$what. Abra o MIND nele, com a tela e a sincronização ligadas, no mesmo Wi-Fi deste aparelho. " +
        "Se continuar, confira o IP e a porta que a tela Dispositivos dele mostra."
}

/**
 * Where the paired devices are. An address can go stale at any time (the router gives another one), so a connection
 * tries each place the device may be and searches the network again when none of them answers.
 */
internal class PeerFinder(private val discovery: Discovery, private val defaultPort: Int?) {
    /** The devices visible on the network since they last failed to answer. */
    val seen = mutableMapOf<String, PeerAddress>()
    private val sightings = MutableSharedFlow<DiscoveredPeer>(extraBufferCapacity = SIGHTINGS_BUFFER)

    fun sighted(peer: DiscoveredPeer) {
        seen[peer.deviceId] = peer.address
        sightings.tryEmit(peer)
    }

    /** Where it was seen, where it was last reached, and that same host on the usual port. */
    private fun candidates(device: PairedDevice): List<PeerAddress> = listOfNotNull(
        seen[device.deviceId],
        device.address,
        defaultPort?.let { port -> device.address?.copy(port = port) },
    ).distinct()

    /**
     * The first address where [probe] gets through. When none does and the network can be [searching], it is searched
     * again for a new one. A device that cannot be reached stops counting as visible.
     */
    suspend fun reach(device: PairedDevice, searching: Boolean, probe: suspend (PeerAddress) -> Unit): PeerAddress {
        val tried = candidates(device)
        var failure = PeerUnreachableException(Unreachable.NOT_FOUND)
        for (address in tried) {
            try {
                probe(address)
                return address
            } catch (error: PeerUnreachableException) {
                failure = error
            }
        }
        seen.remove(device.deviceId)
        val found = if (searching) search(device.deviceId) else null
        if (found == null || found in tried) throw failure
        probe(found)
        return found
    }

    private suspend fun search(deviceId: String): PeerAddress? = withTimeoutOrNull(SEARCH_WAIT_MS) {
        sightings.onSubscription { discovery.search() }.first { it.deviceId == deviceId }.address
    }
}
