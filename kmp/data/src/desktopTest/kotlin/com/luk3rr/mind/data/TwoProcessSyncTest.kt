/*
 * Filename: TwoProcessSyncTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions")

package com.luk3rr.mind.data

import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val ANSWER_WAIT_S = 60L
private const val POLL_MS = 100L
private const val POLLS = 100

/** A device running as its own process (see `SyncProcess.kt`), driven line by line. */
private class DeviceProcess(val dir: File, name: String) {
    private val process: Process = ProcessBuilder(
        File(System.getProperty("java.home"), "bin/java").path,
        "-cp",
        System.getProperty("java.class.path"),
        "com.luk3rr.mind.data.SyncProcessKt",
        dir.path,
        name,
    ).redirectError(File(dir, "process.err")).start()
    private val input = BufferedReader(InputStreamReader(process.inputStream))
    val deviceId: String = readLine().removePrefix("READY ")

    private fun readLine(): String = checkNotNull(input.readLine()) {
        "the device process ended: ${File(dir, "process.err").readText()}"
    }

    /** Sends a command and returns what follows `OK`; a failure of the command fails the test. */
    fun ask(command: String): String {
        process.outputStream.write("$command\n".toByteArray())
        process.outputStream.flush()
        val answer = readLine()
        check(answer.startsWith("OK")) { "$command -> $answer" }
        return answer.removePrefix("OK").trim()
    }

    fun quit() {
        runCatching { ask("QUIT") }
        process.waitFor(ANSWER_WAIT_S, TimeUnit.SECONDS)
        process.destroyForcibly()
    }
}

private fun names(topics: String) = topics.split("|").map { it.substringAfter('=') }

private fun waitFor(what: String, why: () -> String = { "" }, check: () -> Boolean) {
    repeat(POLLS) {
        if (check()) return
        Thread.sleep(POLL_MS)
    }
    error("gave up waiting for: $what. ${why()}")
}

/** Two devices as two processes with their own data folders, over real TLS on this machine. */
class TwoProcessSyncTest {
    private fun twoFolders(): Pair<File, File> {
        val a = copyFixtureDataDir("practice", DEVICE_FOLDER).also {
            File(it, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        Device(a, "a", scope).also {
            runBlocking { it.engine.syncIdOf(1) }
            it.stop()
        }
        scope.cancel()
        val b = java.nio.file.Files.createTempDirectory("mind-process-b-").toFile().also { a.copyRecursively(it, true) }
        File(b, "sync").deleteRecursively()
        return a to b
    }

    @Test
    fun twoProcessesPairSyncResolveAConflictAndLeaveNoPortOpen() {
        val (aDir, bDir) = twoFolders()
        val a = DeviceProcess(aDir, "a")
        val b = DeviceProcess(bDir, "b")
        try {
            val port = a.ask("ENABLE").toInt()
            b.ask("ENABLE")
            val (code, address) = a.ask("INVITE").split(" ")
            b.ask("PAIR $code $address")
            val syncId = a.ask("SYNCID")
            a.ask("LINK ${b.deviceId} $syncId")
            b.ask("LINK ${a.deviceId} $syncId")

            a.ask("RENAME Chemistry Chemistry_from_a")
            assertEquals("PULLED", b.ask("SYNC"))
            assertTrue("Chemistry_from_a" in names(b.ask("TOPICS")))

            b.ask("RENAME Geology Geology_from_b")
            assertEquals("ASKED_PEER", b.ask("SYNC"))
            // polling the topics would open the workspace over and over, and Windows will not swap an open file
            waitFor("a receives the change of b", { "a syncing by hand says: ${a.ask("SYNC")}" }) {
                // a read can meet the swap of the file on Windows; the next try sees the new one
                val first = runCatching { a.ask("VECTOR") }.getOrNull()
                first != null && first == runCatching { b.ask("VECTOR") }.getOrNull()
            }
            assertEquals(a.ask("TOPICS"), b.ask("TOPICS"))

            a.ask("RENAME Chemistry_from_a Chemistry_again_a")
            b.ask("RENAME Geology_from_b Geology_again_b")
            assertEquals("CONFLICT", b.ask("SYNC"))
            assertEquals("1", b.ask("CONFLICTS"))
            b.ask("RESOLVE ${a.deviceId} $syncId REMOTE")
            assertEquals(a.ask("TOPICS"), b.ask("TOPICS"))

            assertEquals("null", a.ask("DISABLE"))
            assertFailsWith<ConnectException> { Socket("127.0.0.1", port) }
            keepForTheElectronCore(bDir, b.ask("TOPICS"))
        } finally {
            a.quit()
            b.quit()
        }
    }

    /** Keeps the folder of the second device where `scripts/parity/reopen.ts` opens it with the Electron core. */
    private fun keepForTheElectronCore(dir: File, topics: String) {
        val target =
            File(
                checkNotNull(System.getProperty("mind.reopenDir")) {
                    "mind.reopenDir is not set"
                },
                "synced-two-processes",
            )
        target.deleteRecursively()
        dir.copyRecursively(target)
        File(target, "workspaces/$DEVICE_FOLDER").listFiles { file ->
            file.name.endsWith("-wal") ||
                file.name.endsWith("-shm")
        }
            ?.forEach { it.delete() }
        File(target, "process.err").delete()
        val rows = topics.split("|").joinToString(",") {
            """{"id":${it.substringBefore('=')},"name":"${it.substringAfter('=')}"}"""
        }
        File(
            target,
            "expected.json",
        ).writeText("""{"workspaceFolder":"$DEVICE_FOLDER","cardState":[],"reviewLog":[],"topics":[$rows]}""")
    }
}
