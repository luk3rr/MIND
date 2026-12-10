/*
 * Filename: LocalAddress.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/** Interfaces of VPNs, containers, virtual machines and mobile data: a device beside this one is not behind them. */
private val NOT_THE_LAN_NAMES =
    Regex("^(docker|br-|veth|virbr|vmnet|vboxnet|lxc|lxd|tun|tap|utun|wg|zt|ham|tailscale|ppp|ipsec|rmnet|dummy)")

/** Windows names its interfaces `eth3` or `net1`; only the description tells the virtual ones. */
private val NOT_THE_LAN_DESCRIPTIONS =
    Regex("virtualbox|vmware|hamachi|wireguard|tailscale|zerotier|vpn|tap-", RegexOption.IGNORE_CASE)

/**
 * A virtual switch of Hyper-V: it may be internal to the computer or carry its real network, so it is kept and used
 * after the others. The card of a Hyper-V virtual machine has another description and is a normal one.
 */
private val SWITCH_DESCRIPTION = Regex("hyper-v virtual|vethernet", RegexOption.IGNORE_CASE)

/** What matters of a network interface to choose where to look for other devices. */
internal data class Nic(
    val name: String,
    val description: String,
    val up: Boolean,
    val loopback: Boolean,
    val virtual: Boolean,
    val pointToPoint: Boolean,
    val addresses: List<InetAddress>,
)

private fun systemNics(): List<Nic> = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().mapNotNull {
    runCatching {
        Nic(
            it.name,
            it.displayName.orEmpty(),
            it.isUp,
            it.isLoopback,
            it.isVirtual,
            it.isPointToPoint,
            it.inetAddresses.toList(),
        )
    }.getOrNull()
}

/**
 * The private IPv4 addresses of this device on real local networks (cable and Wi-Fi), the ones other devices can
 * reach it at. Empty when it is on none.
 */
internal fun lanAddresses(nics: List<Nic> = systemNics()): List<Inet4Address> = nics
    .filter { it.up && !it.loopback && !it.virtual && !it.pointToPoint }
    .filterNot {
        NOT_THE_LAN_NAMES.containsMatchIn(it.name) || NOT_THE_LAN_DESCRIPTIONS.containsMatchIn(it.description)
    }
    .sortedBy { SWITCH_DESCRIPTION.containsMatchIn(it.description) }
    .flatMap { it.addresses }
    .filterIsInstance<Inet4Address>()
    .filter { it.isSiteLocalAddress }

/**
 * The address of this device on the local network (a private IPv4 one such as 192.168.x.x), or `null` when it has
 * none. The pairing offer carries it so the other device knows where to connect.
 */
fun localNetworkHost(): String? = lanAddresses().firstOrNull()?.hostAddress
