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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tab = AppTab.entries.firstOrNull { it.name.equals(intent.getStringExtra("tab"), ignoreCase = true) }
        val dataDir = java.io.File(filesDir, "mind").absolutePath
        setContent { App(tab ?: AppTab.SKELETON, { MindCore.open(it, System::currentTimeMillis) }, dataDir) }
    }
}
