/*
 * Filename: SyncApi.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/** The refusals of a whole device whose message is already written for the person. */
val EXPLAINED_REFUSALS: Set<SyncErrorCode> = setOf(SyncErrorCode.CLOCK_SKEW, SyncErrorCode.PROTOCOL_VERSION)

/** What a synchronization did with one workspace. */
enum class SyncAction {
    /** Both sides already had the same data. */
    NOTHING,

    /** Changes of the other device arrived here, or the whole workspace for the first time. */
    PULLED,

    /** Nothing arrived, and the other device was asked to fetch what it lacks. */
    ASKED_PEER,

    /** Something went wrong; nothing was changed. */
    FAILED,
}

data class WorkspaceOutcome(val syncId: String, val name: String, val action: SyncAction, val message: String? = null)

/**
 * What a synchronization with one device did. [problem] is set when no workspace was exchanged: the device could not be
 * reached, or [refusal] says why the exchange with it was refused.
 */
data class DeviceOutcome(
    val deviceId: String,
    val name: String,
    val workspaces: List<WorkspaceOutcome>,
    val problem: String? = null,
    val refusal: SyncErrorCode? = null,
)

/** A workspace of this device, and whether it goes to a given device. [syncId] is `null` until it is first linked. */
data class LinkView(val workspaceId: Int, val name: String, val syncId: String?, val linked: Boolean)

/** A workspace the other device offers that this one does not have. */
data class RemoteView(val syncId: String, val name: String, val linked: Boolean)

data class DeviceView(
    val deviceId: String,
    val name: String,
    val online: Boolean,
    val lastSyncAtMs: Long?,
    /** Why the last exchange with this device failed; `null` when it worked. */
    val problem: SyncProblem?,
    val workspaces: List<LinkView>,
    val available: List<RemoteView>,
)

/** What the device that offers pairing shows: a code to type, where it listens and the QR code for cameras. */
data class PairingInvite(val code: String, val address: String, val qrText: String, val expiresAtMs: Long)

/** A device that announced itself on the network and is not paired yet. */
data class NearbyView(val deviceId: String, val name: String, val address: PeerAddress)

/** Everything the screens of synchronization show. */
data class SyncStatus(
    val enabled: Boolean,
    val deviceName: String,
    val port: Int?,
    val devices: List<DeviceView>,
    val nearby: List<NearbyView>,
    /** A short sentence about the last exchange that changed something, for the notice of the home screen. */
    val lastExchange: LastExchange?,
    /** Whether the exchange happens by itself, and why not when it does not. */
    val live: LiveState = LiveState.OFF,
)

data class LastExchange(val deviceName: String, val atMs: Long, val workspaces: List<String>)

/** What the screens and the app use to synchronize. Failures of the protocol are [SyncException]s. */
@Suppress("TooManyFunctions") // one function per thing the person can do
interface SyncApi {
    val status: StateFlow<SyncStatus>

    /** What each exchange changed in this device, so open screens read it again; it holds no content. */
    val dataChanged: Flow<DataChanged> get() = emptyFlow()

    /** Brings the state of a previous run back (the server and the discovery start again if synchronization is on). */
    suspend fun start()

    /** Closes the port and leaves the network without changing the choice of the person (the app is closing). */
    suspend fun stop()

    /**
     * Pausing stops everything automatic (notices, answers to notices, exchange on finding a device); resuming
     * restarts it.
     */
    suspend fun setPaused(on: Boolean)

    /** Turning it on opens the port and announces the device; turning it off closes both. */
    suspend fun setEnabled(on: Boolean)

    /** The code (and QR code) another device uses to pair with this one; needs synchronization on. */
    suspend fun offerPairing(): PairingInvite

    /**
     * Pairs with the device that made the invite: with the text of its QR code, or with the code the person typed and
     * the [address] where that device listens (shown next to the code, or found on the network).
     */
    suspend fun pair(offerOrCode: String, address: PeerAddress? = null): PairedDevice

    suspend fun forget(deviceId: String)

    /** The id that identifies a workspace on every device; the first time it is made. */
    suspend fun syncIdOf(workspaceId: Int): String

    suspend fun link(deviceId: String, syncId: String, linked: Boolean)

    /** Exchanges with one device, or with every paired device when [deviceId] is `null`. */
    suspend fun syncNow(deviceId: String? = null): List<DeviceOutcome>

    /** What the exchanges of this device did, newest first. */
    suspend fun history(): SyncHistory

    /**
     * The versions that lost to a concurrent one in the workspace [workspaceId] (when given), the planning and the
     * collections of this device, the newest first.
     */
    suspend fun lostVersions(workspaceId: Int?): LostList = LostList(0, emptyList())

    /**
     * Brings [version] back as a change of this device (see [ChangeLog.restore]); it goes to the paired devices like
     * any other. [workspaceId] is the workspace the list was read for.
     */
    suspend fun restoreVersion(workspaceId: Int?, version: LostVersion): Restoration =
        Restoration.Refused(RestoreRefusal.GONE)

    /** Tells where a paired device is when discovery does not find it; the certificate is checked on the first call. */
    suspend fun setAddress(deviceId: String, host: String, port: Int)
}
