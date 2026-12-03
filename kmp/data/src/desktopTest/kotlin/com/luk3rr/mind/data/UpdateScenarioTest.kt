/*
 * Filename: UpdateScenarioTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.LinkOpener
import com.luk3rr.mind.core.settings.HttpFetch
import com.luk3rr.mind.core.settings.HttpReply
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

/** Answers each request with what GitHub answered the TypeScript core, expecting the same address and headers. */
private class RecordedReleases(requests: JsonArray) : HttpFetch {
    private val pending = requests.map { it.jsonObject }.toMutableList()
    val unused get() = pending.size

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Int): HttpReply {
        val next: JsonObject = pending.removeFirst()
        assertEquals(next.getValue("url").jsonPrimitive.content, url)
        assertEquals(next.getValue("headers").jsonObject.mapValues { it.value.jsonPrimitive.content }, headers)
        val reply = next.getValue("reply").jsonObject
        if ("fail" in reply) throw IOException("offline")
        return HttpReply(
            reply.getValue("status").jsonPrimitive.content.toInt(),
            reply.getValue("body").jsonPrimitive.content,
        )
    }
}

/** Replays the notice of new versions the TypeScript core recorded. */
class UpdateScenarioTest {
    @Test
    fun newVersionsAreAnnouncedLikeTheTypeScriptCoreDoes() = runBlocking {
        val recorded = Json.parseToJsonElement(fixtureText("update/update.json")).jsonObject
        val releases = RecordedReleases(recorded.getValue("requests").jsonArray)
        val opened = mutableListOf<String>()
        val replay = ScenarioReplay(
            copyFixtureDataDir("review", "study"),
            "study",
            http = releases,
            appVersion = recorded.getValue("appVersion").jsonPrimitive.content,
            links = LinkOpener { opened.add(it) },
        )
        replay.start()
        for (step in recorded.getValue("steps").jsonArray.map { it.jsonObject }) {
            val note = step.getValue("note").jsonPrimitive.content
            val answer = replay.run(step)
            assertEquals(step.getValue("ok").jsonPrimitive.content == "true", answer.ok, "$note: ok")
            if (answer.ok) {
                assertEquals(null, jsonDifference(step.getValue("output"), checkNotNull(answer.output)), note)
            } else {
                assertEquals(
                    step.getValue("error").jsonObject.getValue("message").jsonPrimitive.content,
                    answer.message,
                )
            }
        }
        assertEquals(recorded.getValue("opened").jsonArray.map { it.jsonPrimitive.content }, opened)
        assertEquals(0, releases.unused, "requests the TypeScript core made and this one did not")
        replay.close()
    }
}
