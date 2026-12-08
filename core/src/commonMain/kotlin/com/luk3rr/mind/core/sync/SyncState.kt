/*
 * Filename: SyncState.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** Why the last exchange with a device failed, and when (epoch milliseconds). */
data class SyncProblem(val message: String, val atMs: Long)

/**
 * A device this one paired with. [address] is where it was last seen; [lastSyncAtMs] is epoch milliseconds; [problem]
 * is set while the last exchange failed and cleared by the next one that works.
 */
data class PairedDevice(
    val deviceId: String,
    val name: String,
    val fingerprint: String,
    val address: PeerAddress? = null,
    val lastSyncAtMs: Long? = null,
    val problem: SyncProblem? = null,
)

/**
 * When each workspace of this device was first seen here, and when each one that is gone was deleted, by sync id
 * (epoch milliseconds). A deletion made after a workspace appeared on a device removes it there too.
 */
data class WorkspacePresence(val seen: Map<String, Long> = emptyMap(), val deleted: Map<String, Long> = emptyMap())

/**
 * What this device remembers about synchronization: whether it is on, who it paired with, which workspaces it has
 * seen and deleted. Every workspace goes to every paired device. It lives outside the databases that are exchanged
 * and never travels in a snapshot.
 */
interface SyncState {
    suspend fun enabled(): Boolean

    suspend fun setEnabled(on: Boolean)

    /** Whether the automatic exchange is paused: nothing is announced, answered or exchanged by itself. */
    suspend fun paused(): Boolean

    suspend fun setPaused(on: Boolean)

    suspend fun paired(): List<PairedDevice>

    suspend fun save(device: PairedDevice)

    suspend fun forget(deviceId: String)

    /** The log of the copy of the workspace [syncId] that [deviceId] was last seen to have. */
    suspend fun setLog(deviceId: String, syncId: String, logId: String)

    /** For every paired device, the log of its copy of the workspace; `null` while that device never showed it. */
    suspend fun linkedLogs(syncId: String): List<String?>

    suspend fun presence(): WorkspacePresence

    suspend fun savePresence(presence: WorkspacePresence)
}

/** A workspace of this device, as the registry knows it. */
data class LocalWorkspace(val id: Int, val name: String, val folder: String)

/** The workspaces of this device, as far as synchronization needs them. */
interface WorkspaceCatalog {
    suspend fun list(): List<LocalWorkspace>

    /** A new empty workspace; when the name is taken, a numbered one (`Name (2)`). */
    suspend fun create(name: String): LocalWorkspace

    /**
     * Runs [block] over the log of changes of the workspace, through its open connection when it is open, so that the
     * app keeps working with it. A workspace of an older format is brought up to date first.
     */
    suspend fun <T> exchanging(workspace: LocalWorkspace, block: (ChangeLog) -> T): T

    /** Runs [block] with the workspace closed in this process, and opens it again afterwards if it was open. */
    suspend fun <T> closed(workspace: LocalWorkspace, block: suspend () -> T): T

    /**
     * Deletes the workspace, because another device deleted it, after keeping a backup of it that the person can
     * import; answers where the backup is. When the backup cannot be made this throws and nothing is deleted.
     */
    suspend fun delete(workspace: LocalWorkspace): String
}

/**
 * Opens the channel to a device whose certificate must have [expectedFingerprint]; `null` (only while pairing with a
 * typed code) accepts any certificate, because the pairing proof is what ties the fingerprint to the secret.
 */
fun interface PeerConnector {
    fun connect(address: PeerAddress, expectedFingerprint: String?): PeerClient
}
