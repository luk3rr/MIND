/*
 * Filename: SelfTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.desktop

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.contract.ReaderRenderInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.ingestion.MaterialFile
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.SyncApi
import com.luk3rr.mind.data.JmdnsDiscovery
import com.luk3rr.mind.data.MindSync
import com.luk3rr.mind.data.checkFlowingBooks
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files

private val SAMPLES = listOf("pdfs/three-pages.pdf", "pdfs/scanned.pdf", "docx/sample.docx")
private const val NOTE = "# Osmose\n\nA osmose é a passagem de solvente por uma membrana semipermeável."
private const val LOOPBACK = "127.0.0.1"

private fun <T> Result<T>.value(what: String): T = when (this) {
    is Result.Ok -> data
    is Result.Fail -> error("$what: ${error.message}")
}

private fun step(name: String) = println("self-test: $name")

private class Device(val dir: File, name: String) : AutoCloseable {
    val core: CoreApi
    val sync: SyncApi

    init {
        core = MindSync.openCore(dir.path, System::currentTimeMillis, appVersion = appVersion())
        runBlocking { core.dataFolder.start() }.value("start the data folder")
        sync = checkNotNull(
            MindSync.open(dir.path, core, JmdnsDiscovery(), name, System::currentTimeMillis, appVersion()),
        ) { "no synchronization" }
    }

    override fun close() {
        runBlocking { sync.stop() }
        (core as? AutoCloseable)?.close()
    }
}

/** Reads the sample files, with OCR for the scanned one, draws a page and writes a backup. */
private suspend fun materials(core: CoreApi, samples: File) {
    val workspace = core.workspaces.create(WorkspaceCreateInput("Self test")).value("create a workspace").id
    core.openWorkspace(workspace).value("open the workspace")
    val files = SAMPLES.map { MaterialFile(it.substringAfter('/'), File(samples, it).readBytes()) } +
        MaterialFile("note.md", NOTE.toByteArray())
    val taken = core.materials.importFiles(workspace, files).value("import")
    check(taken.errors.isEmpty()) { "refused: ${taken.errors}" }
    core.materials.awaitJobs()
    val read = core.library.list(WorkspaceOnlyInput(workspace)).value("list").materials
    read.forEach { step("${it.filename} ${it.status} ${it.chunkCount} chunks") }
    val failed = read.filter { it.status != "indexed" || it.chunkCount == 0 }
    check(failed.isEmpty()) {
        failed.joinToString { "${it.filename}: ${it.errorCode} ${it.errorDetail}" }
    }
    val pdf = read.first { it.filename == "three-pages.pdf" }
    val page = core.reader.page(ReaderRenderInput(workspace, pdf.id, 1, 1.0)).value("draw a page")
    step("page drawn ${page.width}x${page.height}")
    var written = 0L
    val sink = object : ByteSink {
        override suspend fun write(bytes: ByteArray, length: Int) {
            written += length
        }
    }
    core.backup.export(workspace, sink).value("export the backup")
    step("backup of $written bytes")
}

/** Pairs two devices of this computer over the loopback: it exercises the certificates, server and client. */
private suspend fun pairing(first: Device, second: Device) {
    first.sync.setEnabled(true)
    second.sync.setEnabled(true)
    val invite = first.sync.offerPairing()
    val port = checkNotNull(first.sync.status.value.port) { "no port" }
    val paired = second.sync.pair(invite.code, PeerAddress(LOOPBACK, port))
    step("paired with ${paired.name}")
    second.sync.syncNow().forEach { check(it.problem == null) { "sync: ${it.problem}" } }
}

/**
 * Exercises, without a window, what depends on the Java runtime and the native libraries that go into the installer.
 * A module missing from the package only shows when the code that needs it runs. Returns the exit code.
 */
internal fun selfTest(samples: File): Int {
    val work = Files.createTempDirectory("mind-self-test").toFile()
    return try {
        runBlocking {
            step("flowing book page drawn ${checkFlowingBooks(File(work, "books"))}")
            Device(File(work, "first"), "first").use { first ->
                materials(first.core, samples)
                Device(File(work, "second"), "second").use { pairing(first, it) }
            }
        }
        step("passed")
        0
    } catch (@Suppress("TooGenericExceptionCaught") failure: Throwable) {
        // A missing module arrives as an Error, not an Exception.
        System.err.println(failure.stackTraceToString())
        1
    } finally {
        work.deleteRecursively()
    }
}
