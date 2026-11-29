/*
 * Filename: VersionVector.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.serialization.Serializable

/** What a comparison of two version vectors says about the data behind them. */
enum class SyncDecision {
    /** Nothing differs. */
    EQUAL,

    /** This side has changes the other side has not seen. */
    LOCAL_NEWER,

    /** The other side has changes this side has not seen. */
    REMOTE_NEWER,

    /** Both sides changed since they last met: the person decides. */
    CONFLICT,
}

/**
 * A counter per device. Every write the app makes bumps the counter of its own device; comparing two vectors
 * tells which side is ahead without trusting any clock. A device that is not in the map counts as zero.
 */
@Serializable
@JvmInline
value class VersionVector(val counters: Map<String, Long> = emptyMap()) {
    /** The counter of [device], zero when unknown. */
    operator fun get(device: String): Long = counters[device] ?: 0L

    /** The same vector without zero entries, so equal vectors have equal maps. */
    fun normalized(): VersionVector = VersionVector(counters.filterValues { it != 0L })

    /** The vector after [device] wrote once. */
    fun bump(device: String): VersionVector = VersionVector(counters + (device to (this[device] + 1))).normalized()

    /** The maximum of each counter: what a device knows after seeing both histories. */
    fun merge(other: VersionVector): VersionVector =
        VersionVector((counters.keys + other.counters.keys).associateWith { maxOf(this[it], other[it]) }).normalized()

    /** How this vector (the local one) relates to [remote]. */
    fun compareTo(remote: VersionVector): SyncDecision {
        val devices = counters.keys + remote.counters.keys
        val localAhead = devices.any { this[it] > remote[it] }
        val remoteAhead = devices.any { remote[it] > this[it] }
        return when {
            localAhead && remoteAhead -> SyncDecision.CONFLICT
            localAhead -> SyncDecision.LOCAL_NEWER
            remoteAhead -> SyncDecision.REMOTE_NEWER
            else -> SyncDecision.EQUAL
        }
    }
}
