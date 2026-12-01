/*
 * Filename: ImageProbeTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.images

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

private fun u32be(value: Int) = bytes(value ushr 24, value ushr 16, value ushr 8, value)

private fun png(width: Int, height: Int, animated: Boolean = false, ended: Boolean = true): ByteArray {
    val header = bytes(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
    val ihdr = u32be(13) + "IHDR".encodeToByteArray() + u32be(width) + u32be(height) + ByteArray(5) + ByteArray(4)
    val actl = if (animated) u32be(0) + "acTL".encodeToByteArray() + ByteArray(4) else ByteArray(0)
    val iend = if (ended) u32be(0) + "IEND".encodeToByteArray() + ByteArray(4) else ByteArray(0)
    return header + ihdr + actl + iend
}

private fun jpeg(width: Int, height: Int, ended: Boolean = true): ByteArray {
    val sof = bytes(0xff, 0xc0, 0, 17, 8, height shr 8, height, width shr 8, width, 3) + ByteArray(9)
    return bytes(0xff, 0xd8) + bytes(0xff, 0xe0, 0, 4, 0, 0) + sof + if (ended) bytes(0xff, 0xd9) else ByteArray(0)
}

private fun gif(frames: Int): ByteArray {
    val head = "GIF89a".encodeToByteArray() + bytes(1, 0, 1, 0, 0, 0, 0)
    val frame = bytes(0x2c, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 1, 0, 0)
    return head + ByteArray(0).let { _ -> (1..frames).fold(ByteArray(0)) { acc, _ -> acc + frame } } + bytes(0x3b)
}

private fun webpLossless(width: Int, height: Int): ByteArray {
    val bits = (width - 1) or ((height - 1) shl 14)
    val body = "WEBPVP8L".encodeToByteArray() + ByteArray(4) + bytes(0x2f, bits, bits shr 8, bits shr 16, bits shr 24)
    val padded = body + ByteArray(6)
    return "RIFF".encodeToByteArray() + bytes(padded.size, 0, 0, 0) + padded
}

class ImageProbeTest {
    @Test
    fun aPngIsReadWithItsSizeAndAnAnimatedOneIsTold() {
        val still = assertNotNull(probeImage(png(16, 12)).info)
        assertEquals(ImageFormat.PNG, still.format)
        assertEquals(16 to 12, still.width to still.height)
        assertFalse(still.animated)
        assertTrue(assertNotNull(probeImage(png(2, 2, animated = true)).info).animated)
        assertEquals(ProbeFailure.CORRUPT, probeImage(png(2, 2, ended = false)).failure)
    }

    @Test
    fun aJpegIsReadAndOneCutBeforeItsEndIsCorrupt() {
        val info = assertNotNull(probeImage(jpeg(30, 20)).info)
        assertEquals(ImageFormat.JPEG, info.format)
        assertEquals(30 to 20, info.width to info.height)
        assertEquals(ProbeFailure.CORRUPT, probeImage(jpeg(30, 20, ended = false)).failure)
    }

    @Test
    fun aGifCountsItsFramesAndAWebpReadsItsHeader() {
        assertFalse(assertNotNull(probeImage(gif(1)).info).animated)
        assertTrue(assertNotNull(probeImage(gif(2)).info).animated)
        assertEquals(ProbeFailure.CORRUPT, probeImage(gif(0)).failure)
        val webp = assertNotNull(probeImage(webpLossless(40, 30)).info)
        assertEquals(ImageFormat.WEBP, webp.format)
        assertEquals(40 to 30, webp.width to webp.height)
    }

    @Test
    fun whatIsNotAPictureOrIsTooBigIsRefused() {
        assertEquals(ProbeFailure.UNSUPPORTED, probeImage(ByteArray(0)).failure)
        assertEquals(ProbeFailure.UNSUPPORTED, probeImage("<svg></svg>".encodeToByteArray()).failure)
        assertEquals(ProbeFailure.TOO_LARGE, probeImage(png(20_000, 20_000)).failure)
        assertEquals(ProbeFailure.CORRUPT, probeImage(png(0, 5)).failure)
    }
}

class ImageRefsTest {
    private val hash = "a".repeat(64)

    private fun images(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun theShapeOfTheContractIsChecked() {
        assertTrue(validImages(null))
        assertTrue(validImages(images("{\"front\":[{\"hash\":\"$hash\",\"alt\":\"x\"}]}")))
        assertFalse(validImages(images("{\"nowhere\":[{\"hash\":\"$hash\"}]}")))
        assertFalse(validImages(images("{\"front\":[{\"hash\":\"short\"}]}")))
        assertFalse(validImages(images("{\"front\":[{\"hash\":\"$hash\",\"extra\":1}]}")))
        assertFalse(validImages(images("{\"front\":{}}")))
    }

    @Test
    fun hashesAreCollectedIncludingTheOriginalsAndEmptyFieldsAreDropped() {
        val other = "b".repeat(64)
        val map = images("{\"front\":[{\"alt\":\"x\",\"source\":\"$other\",\"hash\":\"$hash\"}],\"back\":[]}")
        assertEquals(listOf(hash, other), hashesOf(map))
        val clean = assertNotNull(cleanImages(map))
        assertEquals(setOf("front"), clean.keys)
        assertEquals("[{\"hash\":\"$hash\",\"source\":\"$other\",\"alt\":\"x\"}]", clean.getValue("front").toString())
        assertNull(cleanImages(images("{\"back\":[]}")))
        assertTrue(hashesOf(null).isEmpty())
    }
}
