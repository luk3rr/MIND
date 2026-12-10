/*
 * Filename: NsdDiscovery.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.luk3rr.mind.core.sync.DiscoveredPeer
import com.luk3rr.mind.core.sync.Discovery
import com.luk3rr.mind.core.sync.PeerAddress
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.ConcurrentLinkedQueue

private const val ANDROID_SERVICE_TYPE = "_mind-sync._tcp."
private const val BUFFER = 16

/**
 * Network service discovery on Android, the counterpart of the multicast DNS of the desktop. Nothing is announced or
 * searched before [announce]; [stopAnnounce] stops both. Android resolves one service at a time, so found services
 * wait in a queue.
 */
@Suppress("DEPRECATION")
class NsdDiscovery(context: Context) : Discovery {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val found =
        MutableSharedFlow<DiscoveredPeer>(extraBufferCapacity = BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val waiting = ConcurrentLinkedQueue<NsdServiceInfo>()
    private var resolving = false
    private var own: String? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var search: NsdManager.DiscoveryListener? = null

    override fun announce(port: Int, deviceId: String, name: String) {
        if (registration != null) return
        own = deviceId
        val info = NsdServiceInfo().apply {
            serviceName = deviceId
            serviceType = ANDROID_SERVICE_TYPE
            this.port = port
            setAttribute("deviceId", deviceId)
            setAttribute("name", name)
        }
        registration = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit

            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit

            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit

            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }.also { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, it) }
        search = searchListener().also { nsd.discoverServices(ANDROID_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, it) }
    }

    /** A search that is already running does not report again what it found, so it is started over. */
    @Synchronized
    override fun search() {
        if (registration == null) return
        search?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        waiting.clear()
        search = searchListener().also { nsd.discoverServices(ANDROID_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, it) }
    }

    override fun stopAnnounce() {
        registration?.let { runCatching { nsd.unregisterService(it) } }
        search?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        registration = null
        search = null
        waiting.clear()
    }

    override fun find(): Flow<DiscoveredPeer> = found.asSharedFlow()

    private fun searchListener() = object : NsdManager.DiscoveryListener {
        override fun onServiceFound(info: NsdServiceInfo) {
            waiting.add(info)
            resolveNext()
        }

        override fun onServiceLost(info: NsdServiceInfo) = Unit

        override fun onDiscoveryStarted(type: String) = Unit

        override fun onDiscoveryStopped(type: String) = Unit

        override fun onStartDiscoveryFailed(type: String, errorCode: Int) = Unit

        override fun onStopDiscoveryFailed(type: String, errorCode: Int) = Unit
    }

    @Synchronized
    private fun resolveNext() {
        if (resolving) return
        val next = waiting.poll() ?: return
        resolving = true
        nsd.resolveService(
            next,
            object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = done()

                override fun onServiceResolved(info: NsdServiceInfo) {
                    val deviceId = info.attributes["deviceId"]?.decodeToString()
                    val host = info.host?.hostAddress
                    if (deviceId != null && deviceId != own && host != null) {
                        val name = info.attributes["name"]?.decodeToString().orEmpty()
                        found.tryEmit(DiscoveredPeer(deviceId, name, PeerAddress(host, info.port)))
                    }
                    done()
                }
            },
        )
    }

    private fun done() {
        synchronized(this) { resolving = false }
        resolveNext()
    }
}
