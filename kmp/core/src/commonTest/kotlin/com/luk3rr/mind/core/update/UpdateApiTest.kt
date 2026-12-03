/*
 * Filename: UpdateApiTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.update

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.LinkOpener
import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ReleaseInfo
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.UpdateCheck
import com.luk3rr.mind.core.contract.UpdateDismissInput
import com.luk3rr.mind.core.contract.UpdateEnabledInput
import com.luk3rr.mind.core.settings.HttpFetch
import com.luk3rr.mind.core.settings.HttpReply
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.AppWriter
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

private const val PAGE = "https://github.com/luk3rr/MIND/releases/tag/v1.2.0"

private class Releases(var body: String = """{"tag_name":"v1.2.0","html_url":"$PAGE"}""") : HttpFetch {
    var status = 200
    var failure: Throwable? = null
    var asked = 0

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Int): HttpReply {
        asked += 1
        failure?.let { throw it }
        return HttpReply(status, body)
    }
}

/** The registry of [Memory] with a table of settings. */
private class SettingsFactory(private val memory: Memory) : StoreFactory by memory {
    private val settings = mutableMapOf<String, String>()

    private val app = object : AppWritableStore by memory.app.store {
        override suspend fun settingValues(): Map<String, String> = settings.toMap()

        override suspend fun <T> write(block: AppWriter.() -> T): T = memory.app.store.write {
            val rows = this
            object : AppWriter by rows {
                override fun saveSetting(key: String, value: String) {
                    settings[key] = value
                }
            }.block()
        }
    }

    override suspend fun openApp(dataDir: String): AppStore = app

    override suspend fun openWritableApp(dataDir: String): AppWritableStore = app
}

private fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data

class UpdateApiTest {
    private val factory = SettingsFactory(Memory(MemoryWorkspace()))
    private val releases = Releases()
    private val opened = mutableListOf<String>()
    private var browser: LinkOpener? = LinkOpener { opened.add(it) }

    private fun core() = DefaultCoreApi(
        factory,
        "/data",
        KnownMigrations(app = listOf("a0"), workspace = emptyList()),
        { 0 },
        appVersion = "1.0.0",
        http = releases,
        links = browser,
    ) { 0L }

    private suspend fun look(api: DefaultCoreApi, force: Boolean = false): UpdateCheck = api.updates.check(force).data()

    @Test
    fun theAutomaticCheckObeysTheSettingAndTheAskedOneDoesNot() = runTest {
        val api = core()
        api.openWorkspace(1)
        assertEquals(false, api.updates.setEnabled(UpdateEnabledInput(false)).data().enabled)
        assertEquals("disabled", look(api).outcome)
        assertEquals(0, releases.asked)
        assertEquals("available", look(api, force = true).outcome)
        api.updates.setEnabled(UpdateEnabledInput(true))
        assertEquals(ReleaseInfo("1.2.0", PAGE), look(api).state.available)
        api.updates.dismiss(UpdateDismissInput("1.2.0"))
        val again = look(api)
        assertNull(again.state.available)
        assertEquals("1.2.0", again.release?.version)
    }

    @Test
    fun aFailureIsAnOutcomeAndACancellationIsNotSwallowed() = runTest {
        val api = core()
        releases.status = 500
        assertEquals("error", look(api).outcome)
        releases.status = 200
        releases.body = "[]"
        assertEquals("error", look(api).outcome)
        releases.failure = IllegalStateException("offline")
        assertNull(look(api).state.checkedAt)
        releases.failure = kotlin.coroutines.cancellation.CancellationException("stop")
        val service = UpdateService(releases, "1.0.0") { 0L }
        assertFailsWith<kotlin.coroutines.cancellation.CancellationException> {
            service.check(factory.openApp("/data"), true)
        }
    }

    @Test
    fun thePageOpensOnlyForAReleaseOnOffer() = runTest {
        val api = core()
        assertEquals(ErrorCode.OPEN_FAILED, assertIs<Result.Fail>(api.updates.openRelease()).error.code)
        look(api)
        assertIs<Result.Ok<*>>(api.updates.openRelease())
        assertEquals(listOf(PAGE), opened)

        browser = LinkOpener { false }
        val refused = core()
        look(refused)
        assertEquals(
            "Não foi possível abrir a página da nova versão.",
            assertIs<Result.Fail>(refused.updates.openRelease()).error.message,
        )
        browser = null
        val without = core()
        look(without)
        assertIs<Result.Fail>(without.updates.openRelease())
    }

    @Test
    fun versionsAreReadAndCompared() {
        assertEquals("1.2.3", parseVersion("v1.2.3-rc.1").toString())
        assertNull(parseVersion("1.2"))
        assertNull(parseVersion("1.2.x"))
        assertNull(parseVersion("1.2.1234567"))
        assertEquals(true, Version(1, 10, 0) > Version(1, 9, 9))
        assertFailsWith<IllegalArgumentException> { UpdateDismissInput("1".repeat(33)) }
    }
}
