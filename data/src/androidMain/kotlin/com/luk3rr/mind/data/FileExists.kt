/*
 * Filename: FileExists.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions") // one small function per file operation the platform provides

package com.luk3rr.mind.data

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal actual fun fileExists(path: String): Boolean = File(path).isFile

internal actual fun readTextOrNull(path: String): String? = File(path).takeIf { it.isFile }?.readText()

internal actual fun readBytesOrNull(path: String): ByteArray? = File(path).takeIf { it.isFile }?.readBytes()

internal actual fun keyStoreOf(
    dataDir: String,
    environment: Map<String, String>?,
): com.luk3rr.mind.core.settings.KeyStore =
    FileKeyStore(File(dataDir, "ai"), if (environment == null) ({ System.getenv(it) }) else ({ environment[it] }))

internal actual fun httpFetch(): com.luk3rr.mind.core.settings.HttpFetch = JvmHttpFetch

internal actual fun importFormats(): com.luk3rr.mind.core.importing.ImportFormats = JvmImportFormats

internal actual fun workspaceArchivesOf(dataDir: String): com.luk3rr.mind.core.backup.WorkspaceArchives =
    JvmWorkspaceArchives(dataDir)

internal actual fun planningCopiesOf(dataDir: String): com.luk3rr.mind.core.planning.PlanningCopies =
    JvmPlanningCopies(dataDir)

internal actual fun collectionsCopiesOf(dataDir: String): com.luk3rr.mind.core.collections.CollectionsCopies =
    JvmCollectionCopies(dataDir)

internal actual fun writeBytesAtomically(path: String, bytes: ByteArray) {
    val target = File(path)
    target.absoluteFile.parentFile?.mkdirs()
    // Written beside the target and renamed, so a crash never leaves half a picture under its hash.
    val partial = File(target.absolutePath + "." + android.os.Process.myPid() + ".tmp")
    try {
        partial.writeBytes(bytes)
        java.nio.file.Files.move(
            partial.toPath(),
            target.toPath(),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
        )
    } finally {
        partial.delete()
    }
}

internal actual fun deleteFile(path: String) {
    File(path).delete()
}

internal actual fun renameFile(from: String, to: String) {
    java.nio.file.Files.move(
        File(from).toPath(),
        File(to).toPath(),
        java.nio.file.StandardCopyOption.ATOMIC_MOVE,
    )
}

internal actual fun listFiles(path: String): List<Triple<String, Long, Long>> =
    File(path).listFiles { file -> file.isFile }.orEmpty().map { Triple(it.name, it.length(), it.lastModified()) }

internal actual fun sha256Hex(bytes: ByteArray): String =
    java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

/** Android cannot see the processes of other apps, so a lock is never taken as active there. */
internal actual fun isProcessAlive(pid: Int): Boolean = false

internal actual fun writeTextAtomically(path: String, text: String) {
    val target = File(path)
    target.absoluteFile.parentFile?.mkdirs()
    val temporary = File(target.absolutePath + ".tmp")
    temporary.writeText(text)
    Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
}

internal actual fun createDirectories(path: String) {
    File(path).mkdirs()
}

internal actual fun deleteRecursively(path: String): Boolean = File(path).deleteRecursively()

internal actual fun nfkc(text: String): String = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)

internal actual fun nfd(text: String): String = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)

internal actual fun systemTzOffset(epochMs: Long): Int = -(
    java.util.TimeZone.getDefault().getOffset(epochMs) /
        MS_PER_MINUTE
    )

private const val MS_PER_MINUTE = 60_000

// The app is used on the computer; handing a file to another app on Android needs a provider that is not here.
internal actual fun systemOpener(): com.luk3rr.mind.core.library.FileOpener? = null

// PDFBox needs the desktop Java, so Android reads PDF files with PDFium.
internal actual fun pdfDocuments(dataDir: String): com.luk3rr.mind.core.reader.PdfDocuments? =
    withFlowingBooks(PdfiumDocuments(), dataDir)

// The books live in the private data folder: reading a folder of the person would need a new permission.
internal actual fun bookFiles(dataDir: String): com.luk3rr.mind.core.acervo.BookFiles? =
    FolderBookFiles(dataDir, fixedRoot = "$dataDir/books", receivedFolder = "")

// Android installs updates by hand from the APK; it does not look for them.
internal actual fun linkOpener(): com.luk3rr.mind.core.LinkOpener? = null

internal actual fun isEmptyFolder(path: String): Boolean {
    val folder = java.io.File(path)
    return !folder.exists() || folder.list()?.isEmpty() == true
}
