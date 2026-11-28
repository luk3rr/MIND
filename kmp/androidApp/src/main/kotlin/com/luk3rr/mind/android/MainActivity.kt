/*
 * Filename: MainActivity.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.luk3rr.mind.data.MindCore
import com.luk3rr.mind.ui.App
import com.luk3rr.mind.ui.AppTab
import com.luk3rr.mind.ui.app.MindApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tab = AppTab.entries.firstOrNull { it.name.equals(intent.getStringExtra("tab"), ignoreCase = true) }
        val dataDir = java.io.File(filesDir, "mind").absolutePath
        val open = { dir: String -> MindCore.open(dir, System::currentTimeMillis) }
        setContent {
            if (tab != null) {
                App(tab, open, dataDir)
            } else {
                MindApp(open, dataDir, System::currentTimeMillis, MindCore::deviceTzOffset, keyboardHints = false)
            }
        }
    }
}
