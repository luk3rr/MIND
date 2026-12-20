/*
 * Filename: McpControl.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.CoreApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/** What the settings screen shows about the MCP server of the desktop app. */
data class McpState(
    /** Whether the person turned the server on; it starts off. */
    val enabled: Boolean = false,
    /** Whether it is listening now. */
    val running: Boolean = false,
    /** The address the AI client connects to, while it is listening. */
    val url: String? = null,
    /** The secret the client sends; changing it cuts off the clients that had the old one. */
    val token: String = "",
    /** When on, the tools that change data are off. */
    val readOnly: Boolean = false,
    /** The last calls, the newest first. */
    val log: List<McpLogEntry> = emptyList(),
    /** Why the server could not start, in words for the person. */
    val problem: String? = null,
)

/** What the person can do with the MCP server. Only the desktop app has one (decision M-38, amended). */
interface McpControl {
    val state: StateFlow<McpState>

    /** One signal each time an AI client changed data, so the screens read what they show again. */
    val changes: Flow<Unit> get() = emptyFlow()

    fun setEnabled(on: Boolean)

    fun setReadOnly(on: Boolean)

    /** Makes another token; the one in use stops working. */
    fun newToken()

    fun clearLog()

    /** The core the tools act on: the one the open window uses, or `null` while no folder is open. */
    fun attach(core: CoreApi?)
}
