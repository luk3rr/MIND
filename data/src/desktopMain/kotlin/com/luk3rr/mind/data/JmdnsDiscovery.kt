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
private const val SEARCH_MS = 3_000L

/**
 * Multicast DNS on the desktop. Nothing is sent or listened to before [announce]; [stopAnnounce] leaves the network
 * again. It joins every real local network of the computer and only those: left to itself the library takes the
 * first address of the system, which may be of a VPN or a container, where no other device hears it. The device id
 * and name travel in the service properties; the certificate is never trusted from here (the address only says where
 * to connect, and the connection checks the pinned fingerprint).
 */
class JmdnsDiscovery(private val addresses: () -> List<InetAddress> = { lanAddresses() }) : Discovery {
    constructor(bindTo: InetAddress) : this({ listOf(bindTo) })

    private class Announcement(val port: Int, val deviceId: String, val name: String)

    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "mind-mdns").also { it.isDaemon = true }
    }
    private val found =
        MutableSharedFlow<DiscoveredPeer>(extraBufferCapacity = BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private var joined = mapOf<InetAddress, JmDNS>()
    private var announcement: Announcement? = null

    override fun announce(port: Int, deviceId: String, name: String) {
        worker.execute {
            if (announcement != null) return@execute
            announcement = Announcement(port, deviceId, name)
            join(addresses())
        }
    }

    /** Joins again when the computer changed networks (or was on none), otherwise asks the same ones again. */
    override fun search() {
        worker.execute {
            if (announcement == null) return@execute
            val now = addresses()
            if (now.toSet() != joined.keys) {
                leave()
                join(now)
            } else {
                joined.values.forEach { network ->
                    network.list(SERVICE_TYPE, SEARCH_MS).forEach { report(it) }
                }
            }
        }
    }

    override fun stopAnnounce() {
        worker.execute {
            leave()
            announcement = null
        }
    }

    override fun find(): Flow<DiscoveredPeer> = found.asSharedFlow()

    private fun join(on: List<InetAddress>) {
        val mine = announcement ?: return
        joined = on.mapNotNull { address ->
            // A network that cannot be joined (no multicast on it) must not take the others with it.
            runCatching {
                val network = JmDNS.create(address)
                network.addServiceListener(SERVICE_TYPE, listenerOf(network))
                val properties = mapOf("deviceId" to mine.deviceId, "name" to mine.name)
                network.registerService(ServiceInfo.create(SERVICE_TYPE, mine.deviceId, mine.port, 0, 0, properties))
                address to network
            }.getOrNull()
        }.toMap()
    }

    private fun leave() {
        joined.values.forEach {
            runCatching {
                it.unregisterAllServices()
                it.close()
            }
        }
        joined = emptyMap()
    }

    private fun report(info: ServiceInfo) {
        val deviceId = info.getPropertyString("deviceId")
        val host = info.inet4Addresses.firstOrNull()?.hostAddress
        if (deviceId != null && deviceId != announcement?.deviceId && host != null) {
            found.tryEmit(
                DiscoveredPeer(deviceId, info.getPropertyString("name").orEmpty(), PeerAddress(host, info.port)),
            )
        }
    }

    private fun listenerOf(network: JmDNS) = object : ServiceListener {
        override fun serviceAdded(event: ServiceEvent) {
            network.requestServiceInfo(event.type, event.name)
        }

        override fun serviceRemoved(event: ServiceEvent) = Unit

        override fun serviceResolved(event: ServiceEvent) = report(event.info)
    }
}
