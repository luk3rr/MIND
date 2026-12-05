/*
 * Filename: ReaderScenarioTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.contract.CroppedImage
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageTextView
import com.luk3rr.mind.core.contract.ReaderCropInput
import com.luk3rr.mind.core.contract.ReaderInfo
import com.luk3rr.mind.core.contract.ReaderLocateInput
import com.luk3rr.mind.core.contract.ReaderLocation
import com.luk3rr.mind.core.contract.ReaderPageInput
import com.luk3rr.mind.core.contract.ReaderRenderInput
import com.luk3rr.mind.core.contract.ReaderSearch
import com.luk3rr.mind.core.contract.ReaderSearchInput
import com.luk3rr.mind.core.contract.ReaderTargetInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L

/** How far, in PDF points, a box may be from the recorded one, which another engine found. */
private const val ACROSS = 2.0
private const val DOWN = 4.0

private val fixture = Json.parseToJsonElement(fixtureText("reader/reader.json")).jsonObject

private fun JsonElement.number(key: String) = jsonObject.getValue(key).jsonPrimitive.double

private fun JsonElement.list(key: String) = jsonObject.getValue(key).jsonArray

private fun sameBox(expected: JsonElement, actual: JsonElement, where: String) {
    assertTrue(abs(expected.number("x") - actual.number("x")) <= ACROSS, "$where x: $expected $actual")
    assertTrue(abs(expected.number("width") - actual.number("width")) <= ACROSS, "$where width: $expected $actual")
    val middle = { box: JsonElement -> box.number("y") + box.number("height") / 2 }
    assertTrue(abs(middle(expected) - middle(actual)) <= DOWN, "$where y: $expected $actual")
}

private fun sameBoxes(expected: JsonArray, actual: JsonArray, where: String) {
    assertEquals(expected.size, actual.size, where)
    expected.zip(actual).forEach { (a, b) -> sameBox(a, b, where) }
}

private fun sameSize(expected: JsonElement, width: Int, height: Int, where: String) {
    assertTrue(abs(expected.number("width") - width) <= 1, "$where width $width: $expected")
    assertTrue(abs(expected.number("height") - height) <= 1, "$where height $height: $expected")
}

private fun compare(channel: String, expected: JsonElement, actual: Any, where: String) {
    when (actual) {
        is ReaderInfo -> assertEquals(null, jsonDifference(expected, Json.encodeToJsonElement(actual)), where)

        is PageImage -> {
            sameSize(expected, actual.width, actual.height, where)
            val drawn = assertNotNull(ImageIO.read(actual.png.inputStream()))
            assertEquals(actual.width to actual.height, drawn.width to drawn.height)
        }

        is PageTextView -> {
            val mine = Json.encodeToJsonElement(actual)
            val lines = expected.list("lines")
            assertEquals(
                lines.map { it.jsonObject.getValue("text").jsonPrimitive.content.trimEnd() },
                actual.lines.map { it.text },
                where,
            )
            sameBoxes(lines, mine.list("lines"), where)
        }

        is ReaderSearch -> {
            val mine = Json.encodeToJsonElement(actual)
            assertEquals(expected.jsonObject.getValue("truncated").jsonPrimitive.content, "${actual.truncated}", where)
            val hits = expected.list("hits")
            assertEquals(hits.map { it.jsonObject.getValue("page").jsonPrimitive.int }, actual.hits.map { it.page })
            hits.zip(mine.list("hits")).forEach { (a, b) -> sameBoxes(a.list("rects"), b.list("rects"), where) }
        }

        is ReaderLocation -> sameBoxes(expected.list("rects"), Json.encodeToJsonElement(actual).list("rects"), where)

        is CroppedImage -> {
            assertEquals(expected.jsonObject.getValue("mime").jsonPrimitive.content, actual.info.mime)
            sameSize(expected, actual.info.width, actual.info.height, where)
        }

        else -> assertEquals("reader:savePosition", channel, where)
    }
}

private suspend fun call(core: CoreApi, channel: String, input: JsonObject): Result<Any> {
    val json = JsonObject(input + ("workspaceId" to JsonPrimitive(1)))
    return when (channel) {
        "reader:info" -> core.reader.info(Json.decodeFromJsonElement(ReaderTargetInput.serializer(), json))

        "reader:page" -> core.reader.page(Json.decodeFromJsonElement(ReaderRenderInput.serializer(), json))

        "reader:text" -> core.reader.text(Json.decodeFromJsonElement(ReaderPageInput.serializer(), json))

        "reader:search" -> core.reader.search(Json.decodeFromJsonElement(ReaderSearchInput.serializer(), json))

        "reader:locate" -> core.reader.locate(Json.decodeFromJsonElement(ReaderLocateInput.serializer(), json))

        "reader:savePosition" -> core.reader.savePosition(
            Json.decodeFromJsonElement(ReaderPageInput.serializer(), json),
        )

        "reader:cropRegion" -> core.reader.cropRegion(Json.decodeFromJsonElement(ReaderCropInput.serializer(), json))

        else -> error("unknown channel $channel")
    }
}

/** The study workspace with the example PDFs added as the recorded scenario has them. */
private suspend fun prepared(): File {
    val dir = copyFixtureDataDir("study", "study")
    File(dir, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
    val store = BundledStoreFactory().openWritableWorkspace(dir.absolutePath, "study")
    for ((index, material) in fixture.list("materials").withIndex()) {
        val name = material.jsonObject.getValue("file").jsonPrimitive.content
        val stored = "files/reader$index/$name"
        val target = File(dir, "workspaces/study/$stored").apply { parentFile.mkdirs() }
        if (name.endsWith(".pdf")) {
            File("../fixtures/pdfs/$name").copyTo(target)
        } else {
            target.writeText("Texto simples.\n")
        }
        val kind = material.jsonObject.getValue("kind").jsonPrimitive.content
        val id = store.write { insertMaterial(name, kind, name, stored, null, "2026-03-10T15:00:00.000Z") }
        assertEquals(material.jsonObject.getValue("id").jsonPrimitive.int, id)
    }
    store.close()
    return dir
}

/** Replays the recorded answers about the example PDFs, over the PDFBox reader. */
class ReaderScenarioTest {
    @Test
    fun theReaderAnswersAsRecorded() = runBlocking {
        val dir = prepared()
        val core = DefaultCoreApi(
            BundledStoreFactory(),
            dir.absolutePath,
            MindCore.known,
            normalizer = platformNormalizer,
            pdfs = PdfBoxDocuments(),
        ) { NOW }
        check(core.openWorkspace(1) is Result.Ok)
        fixture.list("steps").forEachIndexed { index, element ->
            val step = element.jsonObject
            val channel = step.getValue("channel").jsonPrimitive.content
            val input = step.getValue("input").jsonObject
            val where = "step $index $channel $input"
            val result = call(core, channel, input)
            val failure = step["error"]?.jsonObject
            if (failure == null) {
                assertTrue(result is Result.Ok, "$where: $result")
                step["output"]?.let { compare(channel, it, result.data, where) }
            } else {
                assertTrue(result is Result.Fail, "$where: $result")
                assertEquals(failure.getValue("code").jsonPrimitive.content, result.error.code.name, where)
                assertEquals(failure.getValue("message").jsonPrimitive.content, result.error.message, where)
            }
        }
        val saved = BundledStoreFactory().openWorkspace(dir.absolutePath, "study")
        val expected = fixture.list("meta").associate {
            it.jsonObject.getValue("key").jsonPrimitive.content to it.jsonObject.getValue("value").jsonPrimitive.content
        }
        // The recordings name the material by its local number; the app now names it by its identifier on every device.
        val keys = expected.keys.associateBy { key ->
            "reader.lastPage." + saved.materialUid(key.substringAfterLast('.').toInt())
        }
        assertEquals(
            expected,
            saved.meta().filterKeys { it.startsWith("reader.") }.mapKeys { keys[it.key] ?: it.key },
        )
        saved.close()
        core.close()
    }
}
