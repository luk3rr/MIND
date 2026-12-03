/*
 * Filename: ImageServiceTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.images

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ImageData
import com.luk3rr.mind.core.contract.ImagePutInput
import com.luk3rr.mind.core.contract.ImagePutOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.ImageFile
import com.luk3rr.mind.core.store.ImageFiles
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

internal fun png(width: Int = 2, height: Int = 2): ByteArray {
    fun u32(value: Int) =
        byteArrayOf((value ushr 24).toByte(), (value ushr 16).toByte(), (value ushr 8).toByte(), value.toByte())
    val header = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
    val ihdr = u32(13) + "IHDR".encodeToByteArray() + u32(width) + u32(height) + ByteArray(5) + ByteArray(4)
    return header + ihdr + u32(0) + "IEND".encodeToByteArray() + ByteArray(4)
}

/** The pictures folder in memory; the "hash" is the text of the bytes so the tests can name the files. */
internal class MemoryFiles : ImageFiles {
    val stored = linkedMapOf<String, ByteArray>()
    val modified = mutableMapOf<String, Long>()
    var clock = 0L

    override suspend fun list() = stored.map { (name, bytes) ->
        ImageFile(
            name,
            bytes.size.toLong(),
            modified[name] ?: 0L,
        )
    }

    override suspend fun read(name: String) = stored[name]

    override suspend fun exists(name: String) = name in stored

    override suspend fun write(name: String, bytes: ByteArray) {
        stored[name] = bytes
        modified[name] = clock
    }

    override suspend fun delete(name: String) {
        stored.remove(name)
    }

    override fun sha256Hex(bytes: ByteArray): String = "%064x".format(bytes.contentHashCode().toLong() and 0xffffffffL)
}

class ImageServiceTest {
    private val files = MemoryFiles()
    private var now = 0L
    private val service = ImageService({ files }, { now })

    private fun put(store: MemoryWorkspace, bytes: ByteArray, confirm: Boolean = false) =
        runTest { service.put(store, ImagePutInput(1, bytes, confirm)) }

    @Test
    fun aPictureIsStoredOnceByItsHashAndReadBackAsADataUrl() = runTest {
        val store = MemoryWorkspace()
        val bytes = png()
        val stored = assertIs<Result.Ok<ImagePutOutput>>(service.put(store, ImagePutInput(1, bytes))).data
        val hash = assertNotNull(stored.ref).hash
        assertEquals(1, files.stored.size)
        assertIs<Result.Ok<ImagePutOutput>>(service.put(store, ImagePutInput(1, bytes)))
        assertEquals(1, files.stored.size)
        val got = assertIs<Result.Ok<ImageData>>(service.get(1, store, hash)).data
        assertTrue(got.dataUrl.startsWith("data:image/png;base64,"))
        assertEquals(2, got.width)
        assertEquals(ErrorCode.IMAGE_NOT_FOUND, assertIs<Result.Fail>(service.get(1, store, "0".repeat(64))).error.code)
    }

    @Test
    fun whatIsNotAPictureIsRefusedAndALargeFileWaitsForAYes() = runTest {
        val store = MemoryWorkspace()
        assertEquals(
            ErrorCode.IMAGE_UNSUPPORTED,
            assertIs<Result.Fail>(service.put(store, ImagePutInput(1, "texto".encodeToByteArray()))).error.code,
        )
        assertEquals(
            ErrorCode.IMAGE_CORRUPT,
            assertIs<Result.Fail>(service.put(store, ImagePutInput(1, png(0, 0)))).error.code,
        )
        val large = png() + ByteArray(LARGE_IMAGE_BYTES)
        val warned = assertIs<Result.Ok<ImagePutOutput>>(service.put(store, ImagePutInput(1, large))).data
        assertEquals("LARGE_FILE", warned.warning)
        assertTrue(files.stored.isEmpty())
        assertTrue(assertIs<Result.Ok<ImagePutOutput>>(service.put(store, ImagePutInput(1, large, true))).data.stored)
    }

    @Test
    fun theStatsCountTheUnusedAndGiveARowToAFileThatHasNone() = runTest {
        val store = MemoryWorkspace()
        val used = assertNotNull(
            assertIs<Result.Ok<ImagePutOutput>>(service.put(store, ImagePutInput(1, png(2, 2)))).data.ref,
        ).hash
        val spare = png(3, 3)
        files.write("${files.sha256Hex(spare)}.png", spare)
        store.payloads = listOf("{\"front\":\"a\",\"back\":\"b\",\"images\":{\"front\":[{\"hash\":\"$used\"}]}}")
        val stats = service.stats(1, store)
        assertEquals(2, stats.count)
        assertEquals(1, stats.unusedCount)
        assertEquals(2, store.pictures.size)
        assertEquals(emptyList(), service.missing(1, store, listOf(used)))
        assertEquals(listOf("f".repeat(64)), service.missing(1, store, listOf(used, "f".repeat(64))))
    }

    @Test
    fun aSweepRemovesTheUnusedPicturesOlderThanTheGraceAndKeepsTheRest() = runTest {
        val store = MemoryWorkspace()
        val a = assertNotNull(
            assertIs<Result.Ok<ImagePutOutput>>(service.put(store, ImagePutInput(1, png(2, 2)))).data.ref,
        ).hash
        files.write("leftover.tmp", ByteArray(4))
        now = 10L
        assertEquals(0, service.sweep(1, store).removed)
        assertEquals(1, service.sweep(1, store, 0).removed)
        assertTrue(a !in store.pictures)
        assertTrue(files.stored.isEmpty())
    }
}
