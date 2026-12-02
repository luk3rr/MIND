/*
 * Filename: SettingsTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.KeySource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SettingsSaveInput
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val COMPAT_KEY = "sk-or-compat-key-1234"

private fun copyKeyFiles(): File {
    val dir = Files.createTempDirectory("mind-keys-").toFile()
    for (name in listOf("keystore.key", "credentials.enc")) {
        File(dir, name).writeBytes(
            checkNotNull(SettingsTest::class.java.getResourceAsStream("/parity/settings/ai/$name")) { name }
                .use { it.readBytes() },
        )
    }
    return dir
}

class SettingsTest {
    @Test
    fun theKeyTheElectronAppStoredIsReadHereAndTheEnvironmentWins() {
        val dir = copyKeyFiles()
        val store = FileKeyStore(dir) { null }
        assertEquals(COMPAT_KEY, store.apiKey())
        assertEquals(KeySource.STORED, store.source())
        val withEnv = FileKeyStore(dir) { if (it == KEY_ENV) "from-env" else null }
        assertEquals("from-env", withEnv.apiKey())
        assertEquals(KeySource.ENVIRONMENT, withEnv.source())
    }

    @Test
    fun aKeySavedHereIsReadBackAndRemoved() {
        val dir = Files.createTempDirectory("mind-keys-").toFile()
        val store = FileKeyStore(dir) { null }
        assertNull(store.apiKey())
        store.save("sk-or-kotlin-key-9876")
        assertEquals("sk-or-kotlin-key-9876", FileKeyStore(dir) { null }.apiKey())
        // The file the Electron code must be able to read: see `scripts/parity/reopen.ts`.
        val target =
            File(checkNotNull(System.getProperty("mind.reopenDir")) { "mind.reopenDir is not set" }, "ai-files")
        target.deleteRecursively()
        dir.copyRecursively(target)
        store.clear()
        assertNull(FileKeyStore(dir) { null }.apiKey())
        assertNull(store.source())
    }

    @Test
    fun aDamagedFileBehavesAsNoKey() {
        val dir = copyKeyFiles()
        File(dir, "credentials.enc").writeBytes(ByteArray(40) { it.toByte() })
        assertNull(FileKeyStore(dir) { null }.apiKey())
    }

    private fun serve(vararg answers: Pair<String, Pair<Int, String>>): Pair<HttpServer, String> {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        for ((path, answer) in answers) {
            server.createContext(path) { exchange ->
                val bytes = answer.second.encodeToByteArray()
                exchange.sendResponseHeaders(answer.first, if (bytes.isEmpty()) -1 else bytes.size.toLong())
                if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
                exchange.close()
            }
        }
        server.start()
        return server to "http://127.0.0.1:${server.address.port}"
    }

    private fun run(base: String, block: suspend (ScenarioReplay) -> Unit) = runBlocking {
        val replay = ScenarioReplay(copyFixtureDataDir("review", "study"), "study", JvmHttpFetch, base)
        replay.start()
        try {
            block(replay)
        } finally {
            replay.close()
        }
    }

    @Test
    fun theConnectionTestSaysWhatHappenedInPortuguese() {
        val answers = listOf(
            200 to "Conexão com o OpenRouter funcionando.",
            401 to "O OpenRouter recusou a chave. Confira se ela está correta.",
            403 to "O OpenRouter recusou a chave. Confira se ela está correta.",
            500 to "O OpenRouter respondeu com o erro 500.",
        )
        for ((status, message) in answers) {
            val (server, base) = serve("/auth/key" to (status to "{}"))
            try {
                run(base) { replay ->
                    assertEquals(
                        "Nenhuma chave configurada.",
                        assertIs<Result.Ok<*>>(replay.core.settings.testConnection()).data.let {
                            (it as com.luk3rr.mind.core.contract.ConnectionResult).message
                        },
                    )
                    replay.core.settings.save(SettingsSaveInput(apiKey = "sk-or-test"))
                    val result = assertIs<Result.Ok<com.luk3rr.mind.core.contract.ConnectionResult>>(
                        replay.core.settings.testConnection(),
                    ).data
                    assertEquals(message, result.message)
                    assertEquals(status == 200, result.ok)
                }
            } finally {
                server.stop(0)
            }
        }
    }

    @Test
    fun aConnectionThatCannotBeMadeIsAnAnswerNotAFailure() {
        run("http://127.0.0.1:1") { replay ->
            replay.core.settings.save(SettingsSaveInput(apiKey = "sk-or-test"))
            val result = assertIs<Result.Ok<com.luk3rr.mind.core.contract.ConnectionResult>>(
                replay.core.settings.testConnection(),
            ).data
            assertEquals("Não foi possível falar com o OpenRouter. Verifique a rede.", result.message)
        }
    }

    @Test
    fun theCatalogOfModelsIsKeptAndTheModelsAreListed() {
        val body = """{"data":[{"id":"b/model","pricing":{"prompt":"0.000001","completion":"0.000002"}},""" +
            """{"id":"a/model","pricing":{"prompt":"0.5","completion":"1"}},{"id":"no/price"},{"id":"bad","pricing":{"prompt":"x","completion":"1"}}]}"""
        val (server, base) = serve("/models" to (200 to body))
        try {
            run(base) { replay ->
                assertTrue(
                    assertIs<Result.Ok<com.luk3rr.mind.core.contract.ModelsRefreshed>>(
                        replay.core.settings.refreshModels(),
                    ).data.refreshed,
                )
                val view = assertIs<Result.Ok<com.luk3rr.mind.core.contract.SettingsView>>(
                    replay.core.settings.get(),
                ).data
                assertEquals(listOf("a/model", "b/model"), view.knownModels)
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun aCatalogThatCannotBeFetchedIsNotRefreshed() {
        val (server, base) = serve("/models" to (503 to ""))
        try {
            run(base) { replay ->
                val refreshed =
                    assertIs<Result.Ok<com.luk3rr.mind.core.contract.ModelsRefreshed>>(
                        replay.core.settings.refreshModels(),
                    )
                assertEquals(false, refreshed.data.refreshed)
            }
        } finally {
            server.stop(0)
        }
    }
}
