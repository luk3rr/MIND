/*
 * Filename: FileSyncState.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.PairedDevice
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.SyncJson
import com.luk3rr.mind.core.sync.SyncProblem
import com.luk3rr.mind.core.sync.SyncState
import com.luk3rr.mind.core.sync.WorkspacePresence
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File

/** Everything the state remembers; one JSON file, written in one step. */
private class Snapshot(
    val enabled: Boolean = false,
    val paused: Boolean = false,
    val paired: List<PairedDevice> = emptyList(),
    /** Per device, the log it was last seen to have for each workspace. */
    val logs: Map<String, Map<String, String>> = emptyMap(),
    val presence: WorkspacePresence = WorkspacePresence(),
)

private fun readTimes(json: JsonObject?): Map<String, Long> =
    json.orEmpty().mapNotNull { (id, at) -> at.jsonPrimitive.longOrNull?.let { id to it } }.toMap()

private fun writeTimes(times: Map<String, Long>) = buildJsonObject {
    times.toSortedMap().forEach { (id, at) -> put(id, at) }
}

private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.contentOrNull

private fun readDevice(json: JsonObject): PairedDevice {
    val host = json.text("host")
    val port = json["port"]?.jsonPrimitive?.intOrNull
    return PairedDevice(
        deviceId = json.getValue("deviceId").jsonPrimitive.content,
        name = json.getValue("name").jsonPrimitive.content,
        fingerprint = json.getValue("fingerprint").jsonPrimitive.content,
        address = if (host != null && port != null) PeerAddress(host, port) else null,
        lastSyncAtMs = json["lastSyncAtMs"]?.jsonPrimitive?.longOrNull,
        problem = json.text("problem")?.let { SyncProblem(it, json["problemAtMs"]?.jsonPrimitive?.longOrNull ?: 0L) },
    )
}

private fun writeDevice(device: PairedDevice) = buildJsonObject {
    put("deviceId", device.deviceId)
    put("name", device.name)
    put("fingerprint", device.fingerprint)
    device.address?.let {
        put("host", it.host)
        put("port", it.port)
    }
    device.lastSyncAtMs?.let { put("lastSyncAtMs", it) }
    device.problem?.let {
        put("problem", it.message)
        put("problemAtMs", it.atMs)
    }
}

private fun parse(text: String?): Snapshot {
    val root = text?.let { runCatching { SyncJson.parseToJsonElement(it).jsonObject }.getOrNull() } ?: return Snapshot()
    return Snapshot(
        enabled = root["enabled"]?.jsonPrimitive?.booleanOrNull ?: false,
        paused = root["paused"]?.jsonPrimitive?.booleanOrNull ?: false,
        paired = root["paired"]?.jsonArray.orEmpty().map { readDevice(it.jsonObject) },
        logs = root["logs"]?.jsonObject.orEmpty().mapValues { (_, ids) ->
            ids.jsonObject.mapValues { (_, log) -> log.jsonPrimitive.content }
        },
        presence = WorkspacePresence(
            seen = readTimes(root["seen"]?.jsonObject),
            deleted = readTimes(root["deleted"]?.jsonObject),
        ),
    )
}

private fun render(snapshot: Snapshot): String = buildJsonObject {
    put("enabled", snapshot.enabled)
    put("paused", snapshot.paused)
    put("paired", JsonArray(snapshot.paired.map(::writeDevice)))
    put(
        "logs",
        buildJsonObject {
            snapshot.logs.forEach { (device, ids) ->
                put(device, buildJsonObject { ids.toSortedMap().forEach { (id, log) -> put(id, log) } })
            }
        },
    )
    put("seen", writeTimes(snapshot.presence.seen))
    put("deleted", writeTimes(snapshot.presence.deleted))
}.toString()

/**
 * The state of synchronization of this device, in `<dataDir>/sync/state.json`: outside the databases that are
 * exchanged, so nothing in it can travel in a snapshot.
 */
@Suppress("TooManyFunctions")
class FileSyncState(dataDir: String) : SyncState {
    private val file = File(dataDir, "sync/state.json")
    private val lock = Mutex()

    private suspend fun <T> reading(block: (Snapshot) -> T): T = lock.withLock {
        block(parse(readTextOrNull(file.path)))
    }

    private suspend fun changing(block: (Snapshot) -> Snapshot) = lock.withLock {
        writeTextAtomically(file.path, render(block(parse(readTextOrNull(file.path)))))
    }

    private fun Snapshot.copy(
        enabled: Boolean = this.enabled,
        paused: Boolean = this.paused,
        paired: List<PairedDevice> = this.paired,
        logs: Map<String, Map<String, String>> = this.logs,
        presence: WorkspacePresence = this.presence,
    ) = Snapshot(enabled, paused, paired, logs, presence)

    override suspend fun enabled() = reading { it.enabled }

    override suspend fun setEnabled(on: Boolean) = changing { it.copy(enabled = on) }

    override suspend fun paused() = reading { it.paused }

    override suspend fun setPaused(on: Boolean) = changing { it.copy(paused = on) }

    override suspend fun paired() = reading { it.paired }

    override suspend fun save(device: PairedDevice) =
        changing { it.copy(paired = it.paired.filter { d -> d.deviceId != device.deviceId } + device) }

    override suspend fun forget(deviceId: String) = changing {
        it.copy(
            paired = it.paired.filter { d -> d.deviceId != deviceId },
            logs = it.logs - deviceId,
        )
    }

    override suspend fun setLog(deviceId: String, syncId: String, logId: String) = changing {
        it.copy(logs = it.logs + (deviceId to it.logs[deviceId].orEmpty() + (syncId to logId)))
    }

    override suspend fun linkedLogs(syncId: String) = reading { kept ->
        kept.paired.map { kept.logs[it.deviceId]?.get(syncId) }
    }

    override suspend fun presence() = reading { it.presence }

    override suspend fun savePresence(presence: WorkspacePresence) = changing { it.copy(presence = presence) }
}
