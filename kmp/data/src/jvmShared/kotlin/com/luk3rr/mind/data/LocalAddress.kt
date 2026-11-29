/*
 * Filename: LocalAddress.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * The address of this device on the local network (a private IPv4 one such as 192.168.x.x), or `null` when it has
 * none. The pairing offer carries it so the other device knows where to connect.
 */
fun localNetworkHost(): String? = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    .filter { runCatching { it.isUp && !it.isLoopback && !it.isVirtual }.getOrDefault(false) }
    .flatMap { it.inetAddresses.toList() }
    .filterIsInstance<Inet4Address>()
    .firstOrNull { it.isSiteLocalAddress }
    ?.hostAddress
