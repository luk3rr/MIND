/*
 * Filename: SyncProcess.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.sync.KeepVersion
import com.luk3rr.mind.core.sync.PeerAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.system.exitProcess

/**
 * One device as a process of its own, for the test that makes two of them talk over real TLS. It reads one command
 * per line from the standard input and answers with one line (`OK ...` or `ERROR ...`); `QUIT` ends it.
 *
 *     ENABLE | DISABLE | SYNCID | INVITE | PAIR <code> <host:port> | LINK <device> <syncId> | RENAME <from> <to>
 *     | SYNC | RESOLVE <device> <syncId> LOCAL|REMOTE | TOPICS | VECTOR | CONFLICTS | QUIT
 */
fun main(args: Array<String>) {
    val device = Device(File(args[0]), args[1], CoroutineScope(SupervisorJob() + Dispatchers.Default))
    println("READY ${device.identity.deviceId}")
    System.out.flush()
    for (line in generateSequence(::readlnOrNull)) {
        val words = line.trim().split(" ")
        val answer = runBlocking {
            runCatching { SyncCommands(device).run(words) }
                .getOrElse { "ERROR ${it.javaClass.simpleName} ${it.message}" }
        }
        println(answer)
        System.out.flush()
        if (words[0] == "QUIT") break
    }
    device.stop()
    exitProcess(0)
}

private class SyncCommands(private val device: Device) {
    @Suppress("CyclomaticComplexMethod") // one branch per command of the helper process
    suspend fun run(words: List<String>): String = when (words[0]) {
        "ENABLE" -> enable(true)
        "DISABLE" -> enable(false)
        "SYNCID" -> "OK ${device.engine.syncIdOf(1)}"
        "INVITE" -> device.engine.offerPairing().let { "OK ${it.code} ${it.address}" }
        "PAIR" -> pair(words[1], words[2])
        "LINK" -> link(words[1], words[2])
        "RENAME" -> rename(words[1], words[2])
        "SYNC" -> sync()
        "RESOLVE" -> resolve(words[1], words[2], KeepVersion.valueOf(words[3]))
        "TOPICS" -> topics()
        "VECTOR" -> "OK ${device.vector().counters.toSortedMap()}"
        "CONFLICTS" -> "OK ${device.engine.status.value.conflicts.size}"
        else -> "OK"
    }

    private suspend fun enable(on: Boolean): String {
        device.engine.setEnabled(on)
        return "OK ${device.engine.status.value.port}"
    }

    private suspend fun pair(code: String, address: String): String {
        val where = PeerAddress(address.substringBeforeLast(':'), address.substringAfterLast(':').toInt())
        return "OK ${device.engine.pair(code, where).deviceId}"
    }

    private suspend fun link(deviceId: String, syncId: String): String {
        device.engine.link(deviceId, syncId, true)
        return "OK"
    }

    private suspend fun rename(from: String, to: String): String {
        device.rename(from, to)
        return "OK"
    }

    private suspend fun sync(): String {
        val outcome = device.engine.syncNow().flatMap {
            listOfNotNull(it.problem) + it.workspaces.map { w -> w.action.name + (w.message?.let { m -> ":$m" } ?: "") }
        }
        return "OK ${outcome.joinToString(",")}"
    }

    private suspend fun resolve(deviceId: String, syncId: String, keep: KeepVersion): String {
        device.engine.resolve(deviceId, syncId, keep)
        return "OK"
    }

    private suspend fun topics(): String {
        check(device.core.openWorkspace(1) is Result.Ok)
        val list = (device.core.topics.list(WorkspaceOnlyInput(1)) as Result.Ok).data.topics
        return "OK " + list.joinToString("|") { "${it.id}=${it.name}" }
    }
}
