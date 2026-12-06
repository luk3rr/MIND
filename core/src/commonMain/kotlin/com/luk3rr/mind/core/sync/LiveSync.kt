/*
 * Filename: LiveSync.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** How long after the last write the paired devices are told, so a burst of writes makes one notice. */
internal const val LIVE_QUIET_MS = 2_000L

/** The longest a notice waits since the first write of a burst, so a long burst does not postpone it forever. */
internal const val LIVE_CAP_MS = 10_000L

/** The first wait after a notice that could not be delivered; it doubles each time up to [LIVE_BACKOFF_MAX_MS]. */
internal const val LIVE_BACKOFF_MS = 60_000L

internal const val LIVE_BACKOFF_MAX_MS = 600_000L

/** Whether live synchronization is working, for the screen of devices. */
enum class LiveState {
    /** Synchronization is off. */
    OFF,

    /** Writes reach the paired devices by themselves. */
    LIVE,

    /** The person paused it: only "Synchronize now" exchanges. */
    PAUSED,

    /** No paired device is visible on the network. */
    NO_PEER,

    /** A device could not be reached or refused the last exchange. */
    FAILING,
}

/** What [LiveSync] asks of the engine; every call is about one paired device and one exchanged database. */
internal interface LivePeers {
    /** Where [deviceId] is visible on the network now, or `null`. */
    fun visible(deviceId: String): PeerAddress?

    /** Whether the database [syncId] goes to [device]. */
    suspend fun wants(device: PairedDevice, syncId: String): Boolean

    /** Whether this device has something of [syncId] that [device] is not known to have. */
    suspend fun pending(device: PairedDevice, syncId: String): Boolean

    /** Asks [device] to come and fetch [syncId]. */
    suspend fun notice(device: PairedDevice, address: PeerAddress, syncId: String)

    /** Every database that goes to some device: the sync ids of the workspaces, the planning and the collections. */
    suspend fun everything(): List<String>
}

private class Backoff(var failures: Int = 0, var retry: Job? = null)

/**
 * Tells the paired devices that something was written, so they fetch it without anyone pressing a button. Writes are
 * gathered for [LIVE_QUIET_MS]; only a device that is visible, that the database goes to and that is not known to have
 * everything is told. What could not be delivered waits for the device to be found again or for a growing delay.
 */
internal class LiveSync(
    private val scope: CoroutineScope,
    private val state: SyncState,
    private val peers: LivePeers,
    private val quietMs: Long = LIVE_QUIET_MS,
    private val capMs: Long = LIVE_CAP_MS,
    /** Called when what the status says may have changed, such as a device that could not be told. */
    private val onStatus: () -> Unit = {},
) {
    private val gate = Mutex()
    private val dirty = mutableSetOf<String>()

    /** Per database, who it came from since the last notice, when it did not come from a write made here. */
    private val sources = mutableMapOf<String, MutableSet<String>>()
    private val written = mutableSetOf<String>()
    private val owed = mutableMapOf<String, MutableSet<String>>()
    private val backoff = mutableMapOf<String, Backoff>()
    private var quiet: Job? = null
    private var cap: Job? = null

    /** The devices that could not be told, for the status. */
    fun failing(): Set<String> = backoff.filterValues { it.failures > 0 }.keys.toSet()

    /**
     * Something of [syncId] was written here (no [from]), or arrived from the device [from] and may have to go on to
     * the others; the device it came from is not told about what it just gave.
     */
    fun changed(syncId: String, from: String? = null) {
        dirty += syncId
        if (from == null) written += syncId else sources.getOrPut(syncId) { mutableSetOf() } += from
        backoff.values.forEach { it.retry?.cancel() }
        quiet?.cancel()
        quiet = scope.launch {
            delay(quietMs)
            flushNow()
        }
        if (cap == null) {
            cap = scope.launch {
                delay(capMs)
                flushNow()
            }
        }
    }

    /** The person resumed the automatic exchange: everything is compared again with the devices around. */
    fun resumed() {
        scope.launch { peers.everything().forEach(::changed) }
    }

    /** [deviceId] was found on the network again: what was owed to it is compared once more, without waiting. */
    fun reappeared(deviceId: String) {
        backoff.remove(deviceId)?.retry?.cancel()
        owed.remove(deviceId)?.forEach(::changed)
    }

    /** A full exchange with [deviceId] just ran: what was owed to it is settled. */
    fun settled(deviceId: String) {
        owed.remove(deviceId)
        if (backoff.remove(deviceId)?.also { it.retry?.cancel() } != null) onStatus()
    }

    fun forget(deviceId: String) = settled(deviceId)

    /** Stops every pending notice, as when synchronization is turned off or the app closes. */
    fun stop() {
        quiet?.cancel()
        cap?.cancel()
        quiet = null
        cap = null
        dirty.clear()
        sources.clear()
        written.clear()
        owed.clear()
        backoff.values.forEach { it.retry?.cancel() }
        backoff.clear()
    }

    private suspend fun flushNow() {
        val running = currentCoroutineContext()[Job]
        if (quiet !== running) quiet?.cancel()
        if (cap !== running) cap?.cancel()
        quiet = null
        cap = null
        val automatic = state.enabled() && !state.paused()
        gate.withLock {
            val ids = dirty.toList()
            val origin = sources.toMap()
            val local = written.toSet()
            dirty.clear()
            sources.clear()
            written.clear()
            if (!automatic) {
                owed.clear()
                return
            }
            for (device in state.paired()) {
                tell(device, ids.filter { it in local || origin[it] != setOf(device.deviceId) })
            }
        }
    }

    private suspend fun tell(device: PairedDevice, fresh: List<String>) {
        val ids = (owed.remove(device.deviceId).orEmpty() + fresh).toSet()
        if (ids.isEmpty()) return
        val address = peers.visible(device.deviceId)
        if (address == null || backoff[device.deviceId]?.retry?.isActive == true) {
            owed.getOrPut(device.deviceId) { mutableSetOf() } += ids
            return
        }
        val left = ids.toMutableList()
        while (left.isNotEmpty()) {
            val syncId = left.first()
            try {
                if (peers.wants(device, syncId) && peers.pending(device, syncId)) peers.notice(device, address, syncId)
                left.removeAt(0)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (@Suppress("SwallowedException") refused: SyncException) {
                // The device answered and does not want it (not turned on there): trying again would not change that.
                left.removeAt(0)
            } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") unreachable: Exception) {
                failed(device, left)
                return
            }
        }
        if (backoff.remove(device.deviceId) != null) onStatus()
    }

    private fun failed(device: PairedDevice, left: List<String>) {
        owed.getOrPut(device.deviceId) { mutableSetOf() } += left
        val entry = backoff.getOrPut(device.deviceId) { Backoff() }
        entry.failures++
        onStatus()
        val wait = minOf(LIVE_BACKOFF_MS shl (entry.failures - 1).coerceAtMost(MAX_SHIFT), LIVE_BACKOFF_MAX_MS)
        entry.retry = scope.launch {
            delay(wait)
            entry.retry = null
            gate.withLock {
                if (state.enabled() && !state.paused()) tell(device, emptyList())
            }
        }
    }

    private companion object {
        const val MAX_SHIFT = 10
    }
}
