/*
 * Filename: JmdnsDiscovery.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.DiscoveredPeer
import com.luk3rr.mind.core.sync.Discovery
import com.luk3rr.mind.core.sync.PeerAddress
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.net.InetAddress
import java.util.concurrent.Executors
import javax.jmdns.JmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceInfo
import javax.jmdns.ServiceListener

/** The service type announced and looked for: only MIND devices answer to it. */
internal const val SERVICE_TYPE = "_mind-sync._tcp.local."
private const val BUFFER = 16

/**
 * Multicast DNS on the desktop. Nothing is sent or listened to before [announce]; [stopAnnounce] leaves the network
 * again. The device id and name travel in the service properties; the certificate is never trusted from here (the
 * address only says where to connect, and the connection checks the pinned fingerprint).
 */
class JmdnsDiscovery(private val bindTo: InetAddress? = null) : Discovery {
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "mind-mdns").also { it.isDaemon = true }
    }
    private val found =
        MutableSharedFlow<DiscoveredPeer>(extraBufferCapacity = BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private var jmdns: JmDNS? = null
    private var own: String? = null

    override fun announce(port: Int, deviceId: String, name: String) {
        worker.execute {
            if (jmdns != null) return@execute
            own = deviceId
            val network = if (bindTo != null) JmDNS.create(bindTo) else JmDNS.create()
            network.addServiceListener(SERVICE_TYPE, listener)
            val properties = mapOf("deviceId" to deviceId, "name" to name)
            network.registerService(ServiceInfo.create(SERVICE_TYPE, deviceId, port, 0, 0, properties))
            jmdns = network
        }
    }

    override fun stopAnnounce() {
        worker.execute {
            jmdns?.let {
                it.removeServiceListener(SERVICE_TYPE, listener)
                it.unregisterAllServices()
                it.close()
            }
            jmdns = null
        }
    }

    override fun find(): Flow<DiscoveredPeer> = found.asSharedFlow()

    private val listener = object : ServiceListener {
        override fun serviceAdded(event: ServiceEvent) {
            jmdns?.requestServiceInfo(event.type, event.name)
        }

        override fun serviceRemoved(event: ServiceEvent) = Unit

        override fun serviceResolved(event: ServiceEvent) {
            val info = event.info
            val deviceId = info.getPropertyString("deviceId")
            val host = info.inet4Addresses.firstOrNull()?.hostAddress
            if (deviceId != null && deviceId != own && host != null) {
                found.tryEmit(
                    DiscoveredPeer(deviceId, info.getPropertyString("name").orEmpty(), PeerAddress(host, info.port)),
                )
            }
        }
    }
}
