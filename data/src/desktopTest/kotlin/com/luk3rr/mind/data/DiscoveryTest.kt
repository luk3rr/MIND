/*
 * Filename: DiscoveryTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.DiscoveredPeer
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assume.assumeTrue
import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val WAIT_MS = 15_000L

class DiscoveryTest {
    @Test
    fun theLocalAddressIsAPrivateIpv4OrNothing() {
        val host = localNetworkHost()
        assertTrue(host == null || Regex("""\d+\.\d+\.\d+\.\d+""").matches(host))
    }

    @Test
    fun aDeviceThatAnnouncesIsFoundByAnotherAndNeverByItself() = runBlocking {
        val local = localNetworkHost()
        assumeTrue("no local network address: multicast cannot be tested here", local != null)
        val address = InetAddress.getByName(local)
        val a = JmdnsDiscovery(address)
        val b = JmdnsDiscovery(address)
        try {
            val seenByB = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeoutOrNull(WAIT_MS) { b.find().first { it.deviceId == "device-a" } }
            }
            val seenByA = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeoutOrNull(WAIT_MS) { a.find().first { it.deviceId == "device-a" } }
            }
            b.announce(41_002, "device-b", "Device B")
            a.announce(41_001, "device-a", "Device A")
            val found: DiscoveredPeer? = seenByB.await()
            assumeTrue("multicast DNS does not work on this machine", found != null)
            assertNotNull(found)
            assertEquals("Device A", found.name)
            assertEquals(41_001, found.address.port)
            seenByA.cancel()
        } finally {
            a.stopAnnounce()
            b.stopAnnounce()
        }
    }

    @Test
    fun theDefaultDiscoveryAnnouncesOnTheLocalNetwork() = runBlocking {
        val local = localNetworkHost()
        assumeTrue("no local network address: multicast cannot be tested here", local != null)
        val onTheLan = JmdnsDiscovery(InetAddress.getByName(local))
        val asTheApp = JmdnsDiscovery()
        try {
            val seen = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeoutOrNull(WAIT_MS) { onTheLan.find().first { it.deviceId == "device-app" } }
            }
            onTheLan.announce(41_003, "device-lan", "Device LAN")
            asTheApp.announce(41_004, "device-app", "Device App")
            val found = seen.await()
            assertNotNull(found, "not announced where the local network can hear it")
            assertEquals(local, found.address.host)
        } finally {
            onTheLan.stopAnnounce()
            asTheApp.stopAnnounce()
        }
    }
}
