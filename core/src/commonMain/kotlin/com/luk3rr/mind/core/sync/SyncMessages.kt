/*
 * Filename: SyncMessages.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The protocol version spoken by this app (docs/sync-protocol.md, section 10). */
const val SYNC_PROTOCOL = 10

/** The JSON of the protocol: fields the receiver does not know are ignored, so new ones can be added. */
val SyncJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** The error codes of the protocol; the names are the wire values. */
@Serializable
enum class SyncErrorCode {
    PROTOCOL_VERSION,
    NOT_PAIRED,
    SYNC_OFF,
    PAIR_REFUSED,
    SCHEMA_NEWER,

    /** The two devices do not keep their data in the same format. */
    SCHEMA_DIFFERENT,

    /** The clocks of the two devices, or the date of a change that arrived, are too far apart. */
    CLOCK_SKEW,

    /** Both devices write their changes under the same identifier, as after copying a whole data folder. */
    SAME_WRITER,

    /** What arrived pointed at data this device does not have; nothing was applied. */
    EXCHANGE_INCOMPLETE,
    WRITER_ACTIVE,
    SNAPSHOT_GONE,
    HASH_MISMATCH,
    FOLDER_NOT_CLAIMED,
    OFFER_INVALID,
    OFFER_EXPIRED,

    /** The device does not have the file asked for (or not in the version asked for). */
    FILE_MISSING,

    /** Not part of the wire: the device cannot offer pairing yet (sync is off or it has no network). */
    SYNC_SETUP,
}

/** `{ code, message }`, the body of every failed request. */
@Serializable
data class SyncError(val code: SyncErrorCode, val message: String)

/** A failure of the protocol, thrown by transports and the engine and turned into a [SyncError] on the wire. */
class SyncException(val code: SyncErrorCode, message: String) : Exception(message)

/** `POST /v1/pair` request. */
@Serializable
data class PairRequest(
    /** Proves knowledge of the pairing secret without sending it (see [PairingProofs]). */
    val proof: String,
    val deviceId: String,
    val name: String,
    val certFingerprint: String,
    /** Where the requester's server listens, so the other side can find it again; absent when it is not running. */
    val port: Int? = null,
)

/** The answer of `POST /v1/pair`: who the device is, and its own proof of the secret for the requester to check. */
@Serializable
data class PairReply(val deviceId: String, val name: String, val proof: String)

/** `GET /v1/hello` answer. */
@Serializable
data class Hello(
    val protocol: Int,
    val deviceId: String,
    val name: String,
    val appVersion: String,
    /** The clock of the device, in epoch milliseconds. */
    val nowMs: Long = 0,
)

/**
 * One database in the `GET /v1/workspaces` answer: every workspace of the device, the planning and the collections.
 * [sinceMs] is when the workspace appeared on that device (epoch milliseconds; `0` for the planning and the
 * collections), which tells a deletion made elsewhere before it from one made after it.
 */
@Serializable
data class WorkspaceEntry(
    val syncId: String,
    val name: String,
    val schemaRevision: String,
    val log: LogHead,
    val sinceMs: Long = 0,
)

/** `POST /v1/deletions` body and answer: the workspaces deleted on a device, by sync id, with when (epoch ms). */
@Serializable
data class Deletions(val deleted: Map<String, Long> = emptyMap())

/** An image file the data refers to, named `<hash>.<ext>`. */
@Serializable
data class ManifestFile(val hash: String, val ext: String, val size: Long)

/** `POST /v1/workspaces/{syncId}/snapshots` body. */
@Serializable
data class SnapshotRequest(val nowMs: Long)

/** What a snapshot holds and how to check it (docs/sync-protocol.md, section 7). */
@Serializable
data class SnapshotManifest(
    val snapshotId: String,
    val syncId: String,
    val name: String,
    val schemaRevision: String,
    /** Who writes the database the snapshot was taken from. */
    val writer: String,
    val dbSize: Long,
    val dbSha256: String,
    val files: List<ManifestFile>,
)

/** `POST /v1/workspaces/{syncId}/pull-request` body: where the caller listens, `0` when it does not. */
@Serializable
data class PullRequest(val port: Int)
