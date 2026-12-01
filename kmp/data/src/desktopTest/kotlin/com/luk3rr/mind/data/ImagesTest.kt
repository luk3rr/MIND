/*
 * Filename: ImagesTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ImageGetInput
import com.luk3rr.mind.core.contract.ImagePutInput
import com.luk3rr.mind.core.contract.ImageSweepInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.images.ProbeFailure
import com.luk3rr.mind.core.images.probeImage
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private fun pictureFile(name: String): ByteArray = checkNotNull(
    ImagesTest::class.java.getResourceAsStream("/parity/images/files/$name"),
) { "missing $name" }.use { it.readBytes() }

/** Holds the picture probe and the picture channels to what the TypeScript core does with the same files. */
class ImagesTest {
    @Test
    fun theProbeReadsEveryTestPictureLikeTheTypeScriptProbeDoes() {
        val vectors = Json.parseToJsonElement(fixtureText("images/probe.json")).jsonArray
        assertTrue(vectors.size >= 9)
        for (vector in vectors) {
            val file = vector.jsonObject.getValue("file").jsonPrimitive.content
            val expected = vector.jsonObject.getValue("probe").jsonObject
            val bytes = pictureFile(file)
            val got = probeImage(bytes)
            if (expected.getValue("ok").jsonPrimitive.boolean) {
                val info = expected.getValue("info").jsonObject
                val read = assertNotNull(got.info, file)
                assertEquals(info.getValue("mime").jsonPrimitive.content, read.format.mime, file)
                assertEquals(info.getValue("ext").jsonPrimitive.content, read.format.ext, file)
                assertEquals(info.getValue("width").jsonPrimitive.int, read.width, file)
                assertEquals(info.getValue("height").jsonPrimitive.int, read.height, file)
                assertEquals(info.getValue("animated").jsonPrimitive.boolean, read.animated, file)
            } else {
                val failure = expected.getValue("failure").jsonPrimitive.content.uppercase()
                assertEquals(ProbeFailure.valueOf(failure), got.failure, file)
            }
            assertEquals(vector.jsonObject.getValue("sha256").jsonPrimitive.content, sha256Hex(bytes), file)
        }
    }

    @Test
    fun noContentAtAllIsUnsupportedAndATextFileCalledPngToo() {
        assertEquals(ProbeFailure.UNSUPPORTED, probeImage(ByteArray(0)).failure)
        assertEquals(ProbeFailure.UNSUPPORTED, probeImage("<svg></svg>".toByteArray()).failure)
    }

    private fun with(block: suspend (ScenarioReplay) -> Unit) = runBlocking {
        val replay = ScenarioReplay(copyFixtureDataDir("review", "study"), "study")
        replay.start()
        try {
            block(replay)
        } finally {
            replay.close()
        }
    }

    @Test
    fun aPictureIsStoredOnceByItsHashAndReadBack() = with { replay ->
        val bytes = pictureFile("square.png")
        val put = assertIs<Result.Ok<com.luk3rr.mind.core.contract.ImagePutOutput>>(
            replay.core.images.put(ImagePutInput(1, bytes)),
        ).data
        val hash = checkNotNull(put.ref).hash
        assertEquals(sha256Hex(bytes), hash)
        assertEquals(true, put.stored)
        assertEquals(16, put.info?.width)
        val again = assertIs<Result.Ok<com.luk3rr.mind.core.contract.ImagePutOutput>>(
            replay.core.images.put(ImagePutInput(1, bytes)),
        ).data
        assertEquals(hash, again.ref?.hash)
        val got = assertIs<Result.Ok<com.luk3rr.mind.core.contract.ImageData>>(
            replay.core.images.get(ImageGetInput(1, hash)),
        ).data
        assertTrue(got.dataUrl.startsWith("data:image/png;base64,"))
        assertEquals(
            1,
            File(replay.dir, "workspaces/study/files/images").listFiles { f ->
                f.name.startsWith(hash)
            }?.size,
        )
    }

    @Test
    fun whatIsNotAPictureIsRefusedWithTheCodeOfTheTypeScriptCore() = with { replay ->
        for ((file, code) in listOf(
            "vector.svg" to ErrorCode.IMAGE_UNSUPPORTED,
            "truncated.png" to ErrorCode.IMAGE_CORRUPT,
            "huge-pixels.png" to ErrorCode.IMAGE_TOO_LARGE,
        )) {
            val fail = assertIs<Result.Fail>(replay.core.images.put(ImagePutInput(1, pictureFile(file))), file)
            assertEquals(code, fail.error.code, file)
        }
    }

    @Test
    fun aLargeFileWaitsForAYesAndNothingIsWrittenUntilThen() = with { replay ->
        val png = pictureFile("square.png")
        val large = png.copyOf(png.size + 20 * 1024 * 1024)
        val warned = assertIs<Result.Ok<com.luk3rr.mind.core.contract.ImagePutOutput>>(
            replay.core.images.put(ImagePutInput(1, large)),
        ).data
        assertEquals("LARGE_FILE", warned.warning)
        assertEquals(false, warned.stored)
        val stored = assertIs<Result.Ok<com.luk3rr.mind.core.contract.ImagePutOutput>>(
            replay.core.images.put(ImagePutInput(1, large, confirmLarge = true)),
        ).data
        assertEquals(true, stored.stored)
    }

    @Test
    fun sweepingNowRemovesTheUnusedPicturesAndKeepsTheUsedOnes() = with { replay ->
        val stats = assertIs<Result.Ok<com.luk3rr.mind.core.contract.ImageStats>>(
            replay.core.images.stats(WorkspaceOnlyInput(1)),
        ).data
        assertEquals(2, stats.count)
        assertEquals(1, stats.unusedCount)
        replay.nowMs = System.currentTimeMillis() + 1000
        val swept = assertIs<Result.Ok<com.luk3rr.mind.core.contract.ImageSweepOutput>>(
            replay.core.images.sweep(ImageSweepInput(1, now = true)),
        ).data
        assertEquals(1, swept.removed)
        val after = assertIs<Result.Ok<com.luk3rr.mind.core.contract.ImageStats>>(
            replay.core.images.stats(WorkspaceOnlyInput(1)),
        ).data
        assertEquals(1, after.count)
        assertEquals(0, after.unusedCount)
    }
}
