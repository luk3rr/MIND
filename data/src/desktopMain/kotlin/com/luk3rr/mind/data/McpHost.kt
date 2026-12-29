/*
 * Filename: McpHost.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.mcp.McpAudit
import com.luk3rr.mind.core.mcp.McpControl
import com.luk3rr.mind.core.mcp.McpLogEntry
import com.luk3rr.mind.core.mcp.McpServer
import com.luk3rr.mind.core.mcp.McpState
import com.luk3rr.mind.core.mcp.McpToolbox
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Properties

private const val KEPT_CALLS = 200
private const val TOKEN_BYTES = 24
private const val LOG_FIELDS = 4
private const val TOOL_FIELD = 1
private const val WORKSPACE_FIELD = 2
private const val OUTCOME_FIELD = 3

/** A new secret for the clients: random, in characters that need no escaping in a header or a config file. */
internal fun newMcpToken(): String {
    val bytes = ByteArray(TOKEN_BYTES).also(SecureRandom()::nextBytes)
    return bytes.joinToString("") { "%02x".format(it) }
}

/**
 * The MCP server of the desktop app and what the person set for it. The settings and the record of the calls live in
 * [settingsFile] and [logFile], beside the data folder and never inside it, so they are of this computer and never
 * synchronized (decision M-38, amended). The server is off until the person turns it on.
 */
class McpHost(
    private val settingsFile: File,
    private val logFile: File,
    private val appVersion: String,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val preferredPort: Int = DEFAULT_MCP_PORT,
    private val makeToken: () -> String = ::newMcpToken,
) : McpControl,
    AutoCloseable {
    private val mutable = MutableStateFlow(McpState())
    override val state: StateFlow<McpState> = mutable
    private val writes = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val changes: Flow<Unit> = writes

    private var core: CoreApi? = null
    private var listener: McpHttpServer? = null

    @Volatile
    private var current: McpServer? = null

    @Volatile
    private var token: String = ""

    init {
        val saved = Properties().also { properties ->
            runCatching { settingsFile.inputStream().use(properties::load) }
        }
        token = saved.getProperty("token").orEmpty().ifEmpty { makeToken() }
        mutable.value = McpState(
            enabled = saved.getProperty("enabled") == "true",
            token = token,
            readOnly = saved.getProperty("readOnly") == "true",
            log = readLog(),
        )
        save()
    }

    @Synchronized
    override fun setEnabled(on: Boolean) {
        mutable.update { it.copy(enabled = on) }
        save()
        refresh()
    }

    @Synchronized
    override fun setReadOnly(on: Boolean) {
        mutable.update { it.copy(readOnly = on) }
        save()
    }

    @Synchronized
    override fun newToken() {
        token = makeToken()
        mutable.update { it.copy(token = token) }
        save()
    }

    @Synchronized
    override fun clearLog() {
        runCatching { logFile.delete() }
        mutable.update { it.copy(log = emptyList()) }
    }

    @Synchronized
    override fun attach(core: CoreApi?) {
        this.core = core
        current = core?.let {
            McpServer(McpToolbox(it, DiskImportFiles()), appVersion, {
                mutable.value.readOnly
            }, McpAudit(::record), nowMs) { writes.tryEmit(Unit) }
        }
        refresh()
    }

    /** Starts or stops the listener to match what the person asked and what is open. */
    private fun refresh() {
        val wanted = mutable.value.enabled && core != null
        if (wanted && listener == null) {
            try {
                val started = McpHttpServer.start(preferredPort, { token }, { current })
                listener = started
                mutable.update { it.copy(running = true, url = "http://127.0.0.1:${started.port}/mcp", problem = null) }
            } catch (failure: java.io.IOException) {
                mutable.update {
                    it.copy(running = false, url = null, problem = "Não foi possível abrir a porta: ${failure.message}")
                }
            }
        } else if (!wanted && listener != null) {
            listener?.close()
            listener = null
            mutable.update { it.copy(running = false, url = null, problem = null) }
        }
    }

    @Synchronized
    private fun record(entry: McpLogEntry) {
        mutable.update { it.copy(log = (listOf(entry) + it.log).take(KEPT_CALLS)) }
        runCatching {
            logFile.parentFile?.mkdirs()
            logFile.appendText("${entry.timeMs}\t${entry.tool}\t${entry.workspaceId ?: ""}\t${entry.outcome}\n")
        }
    }

    private fun readLog(): List<McpLogEntry> = runCatching {
        logFile.readLines().takeLast(KEPT_CALLS).reversed().mapNotNull { line ->
            val parts = line.split('\t', limit = LOG_FIELDS)
            val time = parts.getOrNull(0)?.toLongOrNull()
            if (parts.size < LOG_FIELDS ||
                time == null
            ) {
                null
            } else {
                McpLogEntry(time, parts[TOOL_FIELD], parts[WORKSPACE_FIELD].toIntOrNull(), parts[OUTCOME_FIELD])
            }
        }
    }.getOrDefault(emptyList())

    private fun save() {
        val values = mutable.value
        val properties = Properties().apply {
            setProperty("enabled", values.enabled.toString())
            setProperty("readOnly", values.readOnly.toString())
            setProperty("token", token)
        }
        runCatching {
            settingsFile.parentFile?.mkdirs()
            if (!settingsFile.exists()) {
                // The token is a secret of this person: no other user of the computer reads it.
                runCatching {
                    Files.createFile(
                        settingsFile.toPath(),
                        java.nio.file.attribute.PosixFilePermissions.asFileAttribute(
                            PosixFilePermissions.fromString("rw-------"),
                        ),
                    )
                }
            }
            settingsFile.outputStream().use { properties.store(it, "MIND MCP server (this computer only)") }
        }
    }

    @Synchronized
    override fun close() {
        listener?.close()
        listener = null
    }
}
