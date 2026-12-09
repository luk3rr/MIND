/*
 * Filename: FileTransfersTest.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:OptIn(ExperimentalCoroutinesApi::class)

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val KB = 1024
private const val SEEDS = 40

/** What a connection that falls in the middle of a file throws. */
private class ConnectionLost : Exception("connection lost")

/** A part in memory, checked against the content it must end up as. */
private class MemoryTarget(private val expected: ByteArray, var freeBytes: Long = Long.MAX_VALUE / 2) : FileTarget {
    var part = ByteArray(0)
    var placed: ByteArray? = null
    var discarded = 0

    override suspend fun partLength() = part.size.toLong()

    override suspend fun append() = object : Incoming {
        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            part += bytes.copyOfRange(offset, offset + length)
        }

        override fun close() = Unit
    }

    override suspend fun finish(): Boolean {
        val matches = part.contentEquals(expected)
        if (matches) placed = part
        part = ByteArray(0)
        return matches
    }

    override suspend fun discard() {
        discarded++
        part = ByteArray(0)
    }

    override suspend fun free() = freeBytes
}

/**
 * A device with [content]: each read sends what is asked from its start in pieces and, while [falls] has numbers,
 * stops after that many bytes as a connection that fell would. Without the file it answers `FILE_MISSING`.
 */
private class Device(val name: String, private val content: ByteArray?, val falls: ArrayDeque<Int> = ArrayDeque()) {
    val starts = mutableListOf<Long>()

    val source = FileSource(name, name) { from, sink ->
        starts += from
        val bytes = content ?: throw SyncException(SyncErrorCode.FILE_MISSING, "not here")
        val stop = falls.removeFirstOrNull()
        var at = from.toInt()
        var sent = 0
        while (at < bytes.size) {
            val piece = minOf(4 * KB, bytes.size - at)
            if (stop != null && sent + piece > stop) {
                sink.write(bytes, at, stop - sent)
                throw ConnectionLost()
            }
            sink.write(bytes, at, piece)
            at += piece
            sent += piece
        }
    }
}

private fun content(size: Int, seed: Int = 1) = Random(seed).nextBytes(size)

private fun job(
    key: String,
    bytes: ByteArray,
    target: FileTarget,
    vararg devices: Device,
    size: Long = bytes.size.toLong(),
) = FileJob(key, "w", "Material $key", "hash-$key", size, devices.map { it.source }, target)

class FileTransfersTest {
    private fun TestScope.transfers(limit: Long = AUTO_FILE_LIMIT_BYTES, reserve: Long = 0) =
        FileTransfers(this, limit, reserve)

    @Test
    fun aFileArrivesWholeAndLeavesTheQueue() = runTest {
        val bytes = content(300 * KB)
        val target = MemoryTarget(bytes)
        val files = transfers()
        files.resume()
        files.put("w", listOf(job("a", bytes, target, Device("pc", bytes))))
        advanceUntilIdle()
        assertContentEquals(bytes, target.placed)
        assertTrue(files.status.value.files.isEmpty())
    }

    @Test
    fun aDownloadThatFallsGoesOnFromTheByteThatArrivedOnTheSameOrAnotherDevice() = runTest {
        repeat(SEEDS) { seed ->
            val random = Random(seed)
            val bytes = content(64 * KB + random.nextInt(256 * KB), seed)
            val falls = ArrayDeque(List(random.nextInt(4)) { random.nextInt(1, bytes.size) })
            val pc = Device("pc", bytes, falls)
            val laptop = Device("laptop", bytes, ArrayDeque(List(random.nextInt(3)) { random.nextInt(1, bytes.size) }))
            val target = MemoryTarget(bytes)
            val files = transfers()
            files.resume()
            // Every exchange sets the queue again, as the engine does; each round goes on from what is here.
            repeat(8) {
                files.put("w", if (target.placed == null) listOf(job("a", bytes, target, pc, laptop)) else emptyList())
                advanceUntilIdle()
            }
            assertContentEquals(bytes, target.placed, "seed $seed")
            val starts = (pc.starts + laptop.starts).sorted()
            assertEquals(starts.distinct(), starts, "seed $seed: no byte asked twice from the same start")
        }
    }

    @Test
    fun aDeviceWithoutTheFileIsSkippedAndWithNoneTheFileWaits() = runTest {
        val bytes = content(100 * KB)
        val target = MemoryTarget(bytes)
        val files = transfers()
        files.resume()
        files.put("w", listOf(job("a", bytes, target, Device("tablet", null), Device("pc", bytes))))
        advanceUntilIdle()
        assertContentEquals(bytes, target.placed)

        val other = MemoryTarget(bytes)
        files.put("w", listOf(job("b", bytes, other, Device("tablet", null))))
        advanceUntilIdle()
        assertEquals(FileStage.WAITING, files.status.value.files.single().stage)
        files.put("w", listOf(job("b", bytes, other, Device("pc", bytes))))
        advanceUntilIdle()
        assertContentEquals(bytes, other.placed)
    }

    @Test
    fun bytesThatDoNotMatchAreThrownAwayAndTheFileFails() = runTest {
        val bytes = content(50 * KB)
        val target = MemoryTarget(bytes)
        val files = transfers()
        files.resume()
        files.put("w", listOf(job("a", bytes, target, Device("pc", content(50 * KB, seed = 9)))))
        advanceUntilIdle()
        val state = files.status.value.files.single()
        assertEquals(FileStage.FAILED, state.stage)
        assertTrue(state.reason.orEmpty().contains("não confere"))
        assertEquals(0, target.partLength())
    }

    @Test
    fun aFileAboveTheLimitWaitsForThePersonAndThenComes() = runTest {
        val bytes = content(100 * KB)
        val target = MemoryTarget(bytes)
        val files = transfers(limit = 64L * KB)
        files.resume()
        files.put("w", listOf(job("a", bytes, target, Device("pc", bytes))))
        advanceUntilIdle()
        assertEquals(FileStage.TOO_LARGE, files.status.value.files.single().stage)
        files.ask("a")
        advanceUntilIdle()
        assertContentEquals(bytes, target.placed)
    }

    @Test
    fun aFileThatWouldLeaveLessThanTheReserveFreeIsNotFetched() = runTest {
        val bytes = content(100 * KB)
        val target = MemoryTarget(bytes, freeBytes = 1_100L * KB)
        val files = transfers(reserve = 1_024L * KB)
        files.resume()
        files.put("w", listOf(job("a", bytes, target, Device("pc", bytes))))
        advanceUntilIdle()
        assertEquals(FileStage.NO_SPACE, files.status.value.files.single().stage)
        target.freeBytes = 2_000L * KB
        files.put("w", listOf(job("a", bytes, target, Device("pc", bytes))))
        advanceUntilIdle()
        assertContentEquals(bytes, target.placed)
    }

    @Test
    fun aFileNoLongerWantedLeavesTheQueueAndItsPartIsThrownAway() = runTest {
        val bytes = content(100 * KB)
        val target = MemoryTarget(bytes)
        val files = transfers()
        files.put("w", listOf(job("a", bytes, target, Device("pc", bytes))))
        target.part = bytes.copyOf(10 * KB)
        files.put("w", emptyList())
        advanceUntilIdle()
        assertTrue(files.status.value.files.isEmpty())
        assertEquals(1, target.discarded)
    }

    @Test
    fun nothingMovesWhilePausedAndAskedFilesGoFirst() = runTest {
        val first = content(10 * KB, 1)
        val second = content(10 * KB, 2)
        val a = MemoryTarget(first)
        val b = MemoryTarget(second)
        val files = transfers()
        files.put("w", listOf(job("a", first, a, Device("pc", first)), job("b", second, b, Device("pc", second))))
        advanceUntilIdle()
        assertEquals(listOf("a", "b"), files.status.value.files.map { it.key })
        assertTrue(a.placed == null && b.placed == null)
        files.first("b")
        assertEquals(listOf("b", "a"), files.status.value.files.map { it.key })
        files.resume()
        advanceUntilIdle()
        assertContentEquals(first, a.placed)
        assertContentEquals(second, b.placed)
    }
}
