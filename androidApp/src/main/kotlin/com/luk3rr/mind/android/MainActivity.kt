/*
 * Filename: MainActivity.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.android

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.data.MindCore
import com.luk3rr.mind.data.MindSync
import com.luk3rr.mind.data.NsdDiscovery
import com.luk3rr.mind.ui.App
import com.luk3rr.mind.ui.AppTab
import com.luk3rr.mind.ui.app.AndroidMemory
import com.luk3rr.mind.ui.app.AppBrand
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.PickedBook
import com.luk3rr.mind.ui.app.PickedFile
import com.luk3rr.mind.ui.app.PickedItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val COPY_BUFFER = 64 * 1024

class MainActivity : ComponentActivity() {
    private var scanning: CompletableDeferred<String?>? = null
    private val scanner = registerForActivityResult(ScanContract()) { result ->
        scanning?.complete(result.contents)
        scanning = null
    }

    /** Opens the camera to read the QR code of the pairing offer; `null` when the person gives up. */
    private suspend fun scanQr(): String? {
        val answer = CompletableDeferred<String?>()
        scanning = answer
        val options = ScanOptions()
            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setBeepEnabled(false)
            .setOrientationLocked(false)
            .setPrompt("Aponte para o QR code do outro aparelho")
        scanner.launch(options)
        return answer.await()
    }

    private var picking: CompletableDeferred<android.net.Uri?>? = null
    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        picking?.complete(uri)
        picking = null
    }

    /** Opens the file chooser of the device and reads the picture the person chose; `null` when they give up. */
    private suspend fun pickImage(): ByteArray? {
        val answer = CompletableDeferred<android.net.Uri?>()
        picking = answer
        picker.launch("image/*")
        val uri = answer.await() ?: return null
        return withContext(Dispatchers.IO) { contentResolver.openInputStream(uri)?.use { it.readBytes() } }
    }

    private var choosing: CompletableDeferred<android.net.Uri?>? = null
    private val chooser = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        choosing?.complete(uri)
        choosing = null
    }

    /** Opens the file chooser of the device and reads the file the person chose; `null` when they give up. */
    private suspend fun pickFile(extensions: List<String>): PickedFile? {
        val answer = CompletableDeferred<android.net.Uri?>()
        choosing = answer
        chooser.launch("*/*")
        val uri = answer.await() ?: return null
        return withContext(Dispatchers.IO) {
            val name = displayName(uri)
            contentResolver.openInputStream(uri)?.use { PickedFile(name, it.readBytes()) }
                ?.takeIf { it.name.substringAfterLast('.', "").lowercase() in extensions }
        }
    }

    private var choosingMany: CompletableDeferred<List<android.net.Uri>>? = null
    private val manyChooser = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        choosingMany?.complete(uris)
        choosingMany = null
    }

    /** Opens the file chooser of the device for several files; each one is read when its turn comes. */
    @Suppress("UnusedParameter") // every file is offered; the ones the app cannot read are refused with a message
    private suspend fun pickFiles(extensions: List<String>): List<PickedItem> {
        val answer = CompletableDeferred<List<android.net.Uri>>()
        choosingMany = answer
        manyChooser.launch("*/*")
        val uris = answer.await()
        return withContext(Dispatchers.IO) {
            uris.map { uri ->
                PickedItem(displayName(uri)) {
                    withContext(Dispatchers.IO) {
                        contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw java.io.IOException("cannot open $uri")
                    }
                }
            }
        }
    }

    /** Opens the file chooser for a PDF; its bytes are streamed later, since a book may have hundreds of MB. */
    private suspend fun pickBook(): PickedBook? {
        val answer = CompletableDeferred<android.net.Uri?>()
        choosing = answer
        chooser.launch("application/pdf")
        val uri = answer.await() ?: return null
        val name = withContext(Dispatchers.IO) { displayName(uri) }
        // The chooser only offers PDFs; some providers give a name without the extension.
        val pdf = if (name.endsWith(".pdf", ignoreCase = true)) name else "$name.pdf"
        return PickedBook(pdf) { sink ->
            withContext(Dispatchers.IO) {
                val input = contentResolver.openInputStream(uri) ?: throw java.io.IOException("cannot open $pdf")
                input.use {
                    val buffer = ByteArray(COPY_BUFFER)
                    while (true) {
                        val read = it.read(buffer)
                        if (read < 0) break
                        sink.write(buffer, 0, read)
                    }
                }
            }
        }
    }

    private fun displayName(uri: android.net.Uri): String =
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && column >= 0) cursor.getString(column) else null
        } ?: uri.lastPathSegment.orEmpty()

    private var saving: CompletableDeferred<android.net.Uri?>? = null
    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        saving?.complete(uri)
        saving = null
    }

    /** Asks where to save a file and writes the bytes there; `false` when the person gives up. */
    private suspend fun saveFile(suggestedName: String, bytes: ByteArray): Boolean {
        val answer = CompletableDeferred<android.net.Uri?>()
        saving = answer
        saver.launch(suggestedName)
        val uri = answer.await() ?: return false
        withContext(Dispatchers.IO) { contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
        return true
    }

    /** Asks where to save a backup and writes it there; `false` when the person gives up. */
    private suspend fun saveBackup(suggestedName: String, write: suspend (ByteSink) -> Unit): Boolean {
        val answer = CompletableDeferred<android.net.Uri?>()
        saving = answer
        saver.launch(suggestedName)
        val uri = answer.await() ?: return false
        // The backup is built whole in a private file first; the chosen document is touched only once it is complete.
        val draft = java.io.File.createTempFile("mind-backup-", ".part", cacheDir)
        try {
            withContext(Dispatchers.IO) {
                draft.outputStream().use { out ->
                    write(object : ByteSink {
                        override suspend fun write(bytes: ByteArray, length: Int) = out.write(bytes, 0, length)
                    })
                }
                contentResolver.openOutputStream(uri, "wt")?.use { out -> draft.inputStream().use { it.copyTo(out) } }
            }
        } finally {
            draft.delete()
        }
        return true
    }

    /** Asks which backup to read; `null` when the person gives up. */
    private suspend fun chooseBackup(): ByteSource? {
        val answer = CompletableDeferred<android.net.Uri?>()
        choosing = answer
        chooser.launch("application/zip")
        val input = answer.await()?.let { contentResolver.openInputStream(it) }
        return input?.let {
            object : ByteSource {
                override suspend fun read(buffer: ByteArray): Int = withContext(Dispatchers.IO) { it.read(buffer) }

                override fun close() = it.close()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Drawn behind the bars of the system from the first frame; the app adjusts their icons to its theme.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val tab = AppTab.entries.firstOrNull { it.name.equals(intent.getStringExtra("tab"), ignoreCase = true) }
        val dataDir = java.io.File(filesDir, "mind").absolutePath
        // The version of the installed APK, from mind.version: backups and the notice of new versions read it.
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: "0.0.0"
        val open = { dir: String -> MindSync.openCore(dir, System::currentTimeMillis, appVersion = version) }
        setContent {
            if (tab != null) {
                App(tab, open, dataDir)
            } else {
                MindApp(
                    open,
                    dataDir,
                    System::currentTimeMillis,
                    MindCore::deviceTzOffset,
                    keyboardHints = false,
                    brand = AppBrand(version = version),
                    openSync = { dir, core ->
                        MindSync.open(dir, core, NsdDiscovery(this), Build.MODEL, System::currentTimeMillis, version)
                    },
                    scanQr = ::scanQr,
                    pickImage = ::pickImage,
                    pickFile = ::pickFile,
                    pickFiles = ::pickFiles,
                    pickBook = ::pickBook,
                    saveFile = ::saveFile,
                    saveBackup = ::saveBackup,
                    chooseBackup = ::chooseBackup,
                    // Without it every run starts again at the choice of the data folder.
                    memory = AndroidMemory(this),
                )
            }
        }
    }
}
