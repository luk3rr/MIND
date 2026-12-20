/*
 * Filename: McpHostTest.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.ConnectException
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val CARD = """{"kind":"card","subtype":"qa","front":"Capital da França?","back":"Paris"}"""

/** The MCP server of the desktop app over a real data folder, spoken to with a real HTTP client. */
@Suppress("TooManyFunctions") // one test per behaviour, and the helpers that speak HTTP
class McpHostTest {
    private val root = scratchFolder("mind-mcp")
    private val client = HttpClient.newHttpClient()
    private val hosts = mutableListOf<McpHost>()
    private val cores = mutableListOf<CoreApi>()

    @AfterTest
    fun remove() {
        hosts.forEach { it.close() }
        cores.forEach { (it as AutoCloseable).close() }
        root.deleteRecursively()
    }

    private fun host(): McpHost = McpHost(
        File(root, "config/mcp.properties"),
        File(root, "config/mcp.log"),
        "1.0.0",
        { NOW },
        preferredPort = 0,
    ).also { hosts += it }

    private fun core(): CoreApi = runBlocking {
        val core = MindCore.open(File(root, "data").absolutePath, { NOW }, { 0 })
        cores += core
        core.dataFolder.start()
        assertTrue(core.workspaces.create(WorkspaceCreateInput("Biologia")) is Result.Ok)
        core
    }

    private fun started(): McpHost = host().also {
        it.attach(core())
        it.setEnabled(true)
    }

    private fun McpHost.post(
        body: String,
        token: String? = state.value.token,
        origin: String? = null,
    ): HttpResponse<String> {
        val request = HttpRequest.newBuilder(URI(checkNotNull(state.value.url)))
            .POST(HttpRequest.BodyPublishers.ofString(body))
        token?.let { request.header("Authorization", "Bearer $it") }
        origin?.let { request.header("Origin", it) }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun McpHost.rpc(method: String, params: String = "{}") =
        post("""{"jsonrpc":"2.0","id":1,"method":"$method","params":$params}""")

    private fun McpHost.call(tool: String, arguments: String) =
        Json.parseToJsonElement(rpc("tools/call", """{"name":"$tool","arguments":$arguments}""").body())
            .jsonObject["result"]!!.jsonObject

    private fun kotlinx.serialization.json.JsonObject.text() =
        this["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content

    @Test
    fun theServerIsOffUntilThePersonTurnsItOn() {
        val host = host()
        assertFalse(host.state.value.enabled)
        host.attach(core())
        assertFalse(host.state.value.running)
        assertNull(host.state.value.url)
        host.setEnabled(true)
        assertTrue(host.state.value.running)
        assertTrue(checkNotNull(host.state.value.url).startsWith("http://127.0.0.1:"))
        val url = URI(host.state.value.url!!)
        host.setEnabled(false)
        assertFalse(host.state.value.running)
        assertFailsWith<ConnectException> { Socket("127.0.0.1", url.port).close() }
    }

    @Test
    fun withoutAFolderOpenNothingListens() {
        val host = host()
        host.setEnabled(true)
        assertFalse(host.state.value.running)
        host.attach(core())
        assertTrue(host.state.value.running)
        host.attach(null)
        assertFalse(host.state.value.running)
    }

    @Test
    fun aRequestWithoutTheTokenOrWithAnotherOneIsRefused() {
        val host = started()
        assertEquals(401, host.post("{}", token = null).statusCode())
        assertEquals(401, host.post("{}", token = "nope").statusCode())
        assertEquals(200, host.rpc("ping").statusCode())
    }

    @Test
    fun aRequestFromAWebPageIsRefusedEvenWithTheToken() {
        val host = started()
        assertEquals(403, host.post("{}", origin = "http://evil.example").statusCode())
    }

    @Test
    fun aHostNameThatIsNotTheLoopbackIsRefused() {
        val host = started()
        val port = URI(host.state.value.url!!).port
        Socket("127.0.0.1", port).use { socket ->
            val body = "{}"
            socket.getOutputStream().write(
                (
                    "POST /mcp HTTP/1.1\r\nHost: evil.example\r\nAuthorization: Bearer ${host.state.value.token}\r\n" +
                        "Content-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                    ).encodeToByteArray(),
            )
            val status = socket.getInputStream().bufferedReader().readLine()
            assertTrue(" 403 " in status, status)
        }
    }

    @Test
    fun onlyPostOnTheMcpPathIsServed() {
        val host = started()
        val base = host.state.value.url!!
        val get = HttpRequest.newBuilder(URI(base)).header("Authorization", "Bearer ${host.state.value.token}").GET()
        assertEquals(405, client.send(get.build(), HttpResponse.BodyHandlers.ofString()).statusCode())
        val other = HttpRequest.newBuilder(URI(base.removeSuffix("/mcp") + "/other"))
            .header("Authorization", "Bearer ${host.state.value.token}")
            .POST(HttpRequest.BodyPublishers.ofString("{}"))
        assertEquals(404, client.send(other.build(), HttpResponse.BodyHandlers.ofString()).statusCode())
    }

    @Test
    fun aNotificationIsAcceptedWithoutABody() {
        val host = started()
        val answer = host.post("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")
        assertEquals(202, answer.statusCode())
        assertEquals("", answer.body())
    }

    @Test
    fun aNewTokenCutsOffTheClientThatHadTheOldOne() {
        val host = started()
        val old = host.state.value.token
        host.newToken()
        assertNotEquals(old, host.state.value.token)
        assertEquals(401, host.post("{}", token = old).statusCode())
        assertEquals(200, host.rpc("ping").statusCode())
    }

    @Test
    fun theToolsReadAndWriteTheRealWorkspaceAndReadOnlyModeStopsTheWrites() {
        val host = started()
        val listed = host.call("list_workspaces", "{}").text()
        assertTrue("Biologia" in listed, listed)
        val created = host.call("create_item", """{"workspaceId":1,"draft":$CARD}""")
        assertFalse(created["isError"]!!.jsonPrimitive.boolean, created.text())
        val items = host.call("list_items", """{"workspaceId":1}""").text()
        assertTrue("Capital da França?" in items, items)

        host.setReadOnly(true)
        val refused = host.call("create_item", """{"workspaceId":1,"draft":$CARD}""")
        assertTrue(refused["isError"]!!.jsonPrimitive.boolean)
        assertEquals(
            1,
            Regex("Capital da França").findAll(host.call("list_items", """{"workspaceId":1}""").text()).count(),
        )
    }

    @Test
    fun theRecordOfTheCallsSurvivesARestartAndCanBeCleared() {
        val first = started()
        first.call("list_workspaces", "{}")
        first.call("create_item", """{"workspaceId":1,"draft":$CARD}""")
        assertEquals(listOf("create_item", "list_workspaces"), first.state.value.log.map { it.tool })
        first.close()

        val second = host()
        assertEquals(listOf("create_item", "list_workspaces"), second.state.value.log.map { it.tool })
        assertEquals(first.state.value.token, second.state.value.token)
        second.clearLog()
        assertTrue(second.state.value.log.isEmpty())
        assertTrue(host().state.value.log.isEmpty())
    }

    @Test
    fun aWriteByAnAiClientIsAnnouncedToTheWindow() = runBlocking {
        val host = started()
        val seen = kotlinx.coroutines.CompletableDeferred<Unit>()
        val job = launch { host.changes.collect { seen.complete(Unit) } }
        kotlinx.coroutines.yield()
        host.call("list_workspaces", "{}")
        assertFalse(seen.isCompleted)
        host.call("create_item", """{"workspaceId":1,"draft":$CARD}""")
        kotlinx.coroutines.withTimeout(5_000) { seen.await() }
        job.cancel()
    }

    @Test
    fun theTokenAndTheSwitchesAreKeptBetweenRuns() {
        val first = host()
        first.setEnabled(true)
        first.setReadOnly(true)
        val second = host()
        assertTrue(second.state.value.enabled)
        assertTrue(second.state.value.readOnly)
        assertEquals(first.state.value.token, second.state.value.token)
        assertTrue(second.state.value.token.length >= 32)
    }
}
