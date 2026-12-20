/*
 * Filename: Wiring.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.data.McpHost
import com.luk3rr.mind.data.MindSync
import java.io.File

/**
 * The MCP server of the window: its settings (`<prefix>.properties`) and its record of calls (`<prefix>.log`) sit
 * beside the memory of the session, never in the data folder, and the server stops with the window.
 */
@Composable
internal fun rememberMcpHost(prefix: String, version: String): McpHost {
    val host = remember { McpHost(File("$prefix.properties"), File("$prefix.log"), version) }
    DisposableEffect(host) { onDispose { host.close() } }
    return host
}

/** The core of the app over the data folder [dir]. */
internal fun openDesktopCore(dir: String): CoreApi =
    MindSync.openCore(dir, System::currentTimeMillis, appVersion = appVersion())
