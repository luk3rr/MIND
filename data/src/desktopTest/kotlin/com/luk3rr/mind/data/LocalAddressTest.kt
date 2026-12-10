/*
 * Filename: LocalAddressTest.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals

private fun nic(name: String, vararg addresses: String, description: String = name, pointToPoint: Boolean = false) =
    Nic(
        name,
        description,
        up = true,
        loopback = false,
        virtual = false,
        pointToPoint = pointToPoint,
        addresses = addresses.map(InetAddress::getByName),
    )

class LocalAddressTest {
    private fun chosen(vararg nics: Nic) = lanAddresses(nics.toList()).map { it.hostAddress }

    @Test
    fun onlyThePrivateAddressesOfRealNetworksAreUsed() {
        val found = chosen(
            nic("ham0", "25.41.145.173", "2620:9b::1929:91ad"),
            nic("docker0", "172.17.0.1"),
            nic("virbr0", "192.168.122.1"),
            nic("br-1a2b", "172.18.0.1"),
            nic("tun0", "10.8.0.2", pointToPoint = true),
            nic("wg0", "10.9.0.2"),
            nic("rmnet_data0", "10.33.0.4"),
            nic("eth5", "192.168.56.1", description = "VirtualBox Host-Only Ethernet Adapter"),
            nic("enp42s0", "192.168.1.254", "fe80::1"),
            nic("wlan0", "192.168.1.30"),
        )
        assertEquals(listOf("192.168.1.254", "192.168.1.30"), found)
    }

    @Test
    fun withNoLocalNetworkThereIsNoAddress() {
        assertEquals(emptyList(), chosen(nic("ham0", "25.41.145.173"), nic("enp1s0", "8.8.8.8")))
    }
}
