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
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.luk3rr.mind.data.MindCore
import com.luk3rr.mind.data.MindSync
import com.luk3rr.mind.data.NsdDiscovery
import com.luk3rr.mind.ui.App
import com.luk3rr.mind.ui.AppTab
import com.luk3rr.mind.ui.app.MindApp
import kotlinx.coroutines.CompletableDeferred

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tab = AppTab.entries.firstOrNull { it.name.equals(intent.getStringExtra("tab"), ignoreCase = true) }
        val dataDir = java.io.File(filesDir, "mind").absolutePath
        val open = { dir: String -> MindSync.openCore(dir, System::currentTimeMillis) }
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
                    openSync = { dir, core ->
                        MindSync.open(dir, core, NsdDiscovery(this), Build.MODEL, System::currentTimeMillis, "kmp")
                    },
                    scanQr = ::scanQr,
                )
            }
        }
    }
}
