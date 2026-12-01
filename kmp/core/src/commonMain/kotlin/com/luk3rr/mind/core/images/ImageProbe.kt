/*
 * Filename: images/ImageProbe.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("MagicNumber", "ReturnCount", "TooManyFunctions") // a byte-level reader of four file formats

package com.luk3rr.mind.core.images

/** The image formats an item may carry. SVG and everything else is refused. */
enum class ImageFormat(val mime: String, val ext: String) {
    PNG("image/png", "png"),
    JPEG("image/jpeg", "jpg"),
    GIF("image/gif", "gif"),
    WEBP("image/webp", "webp"),
}

/** What the header of a picture says. */
data class ImageInfo(val format: ImageFormat, val width: Int, val height: Int, val animated: Boolean)

enum class ProbeFailure { UNSUPPORTED, CORRUPT, TOO_LARGE }

/** The outcome of reading a picture's header: its [info], or why it is refused. */
data class ProbeResult(val info: ImageInfo?, val failure: ProbeFailure?)

/** A file above this many bytes is refused. */
const val MAX_IMAGE_BYTES = 100 * 1024 * 1024

/** A file at or above this many bytes is accepted only after the person confirms. */
const val LARGE_IMAGE_BYTES = 20 * 1024 * 1024

/** An image with more pixels than this is refused (a decompression bomb can be a tiny file). */
const val MAX_IMAGE_PIXELS = 100_000_000L

private class Dimensions(val width: Int, val height: Int, val animated: Boolean)

private fun ByteArray.u8(at: Int): Int = this[at].toInt() and 0xff

private fun ByteArray.u16be(at: Int): Int = (u8(at) shl 8) or u8(at + 1)

private fun ByteArray.u16le(at: Int): Int = u8(at) or (u8(at + 1) shl 8)

private fun ByteArray.u24le(at: Int): Int = u8(at) or (u8(at + 1) shl 8) or (u8(at + 2) shl 16)

private fun ByteArray.u32be(at: Int): Long =
    (u8(at).toLong() shl 24) or (u8(at + 1).toLong() shl 16) or (u8(at + 2).toLong() shl 8) or u8(at + 3).toLong()

private fun ByteArray.u32le(at: Int): Long = u8(at).toLong() or (u8(at + 1).toLong() shl 8) or
    (u8(at + 2).toLong() shl 16) or (u8(at + 3).toLong() shl 24)

private fun ByteArray.ascii(from: Int, to: Int): String = String(
    CharArray(to - from) {
        this[from + it].toInt().toChar()
    },
)

private fun ByteArray.startsWith(vararg head: Int) = size >= head.size && head.indices.all { u8(it) == head[it] }

private const val PNG_HEADER_MIN = 33
private const val PNG_CHUNK_OVERHEAD = 12

private fun probePng(bytes: ByteArray): Dimensions? {
    if (bytes.size < PNG_HEADER_MIN || bytes.ascii(12, 16) != "IHDR") return null
    val width = bytes.u32be(16)
    val height = bytes.u32be(20)
    var animated = false
    var at = 8
    var ended = false
    while (at + PNG_CHUNK_OVERHEAD <= bytes.size) {
        val length = bytes.u32be(at)
        val type = bytes.ascii(at + 4, at + 8)
        if (type == "acTL") animated = true
        if (at + PNG_CHUNK_OVERHEAD + length > bytes.size) return null
        at += PNG_CHUNK_OVERHEAD + length.toInt()
        if (type == "IEND") {
            ended = true
            break
        }
    }
    // A dimension above what an Int holds is far past the pixel limit, so it only has to stay refused.
    return if (ended) {
        Dimensions(
            width.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            height.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            animated,
        )
    } else {
        null
    }
}

private val SOF_MARKERS = setOf(0xc0, 0xc1, 0xc2, 0xc3, 0xc5, 0xc6, 0xc7, 0xc9, 0xca, 0xcb, 0xcd, 0xce, 0xcf)

private fun hasEndMarkerAfter(bytes: ByteArray, at: Int): Boolean {
    for (index in bytes.size - 2 downTo 0) {
        if (bytes.u8(index) == 0xff && bytes.u8(index + 1) == 0xd9) return index > at
    }
    return false
}

private fun probeJpeg(bytes: ByteArray): Dimensions? {
    var at = 2
    while (at + 4 <= bytes.size) {
        if (bytes.u8(at) != 0xff) return null
        val marker = bytes.u8(at + 1)
        when {
            marker == 0xff -> at += 1

            marker == 0xd8 || marker in 0xd0..0xd7 || marker == 0x01 -> at += 2

            marker in SOF_MARKERS -> {
                if (at + 9 > bytes.size) return null
                // A file cut before its end marker would fail to decode, so it counts as corrupt.
                if (!hasEndMarkerAfter(bytes, at)) return null
                return Dimensions(bytes.u16be(at + 7), bytes.u16be(at + 5), false)
            }

            marker == 0xda -> return null

            else -> at += 2 + bytes.u16be(at + 2)
        }
    }
    return null
}

/** Skips the data sub-blocks that end with a zero-length block; returns the next offset or -1. */
private fun skipSubBlocks(bytes: ByteArray, from: Int): Int {
    var at = from
    while (at < bytes.size) {
        val size = bytes.u8(at)
        at += 1
        if (size == 0) return at
        at += size
    }
    return -1
}

private const val GIF_HEADER_MIN = 14
private const val COLOR_TABLE_FLAG = 0x80
private const val COLOR_TABLE_SIZE_MASK = 0x07
private const val RGB = 3

private fun colorTableBytes(flags: Int) = if (flags and COLOR_TABLE_FLAG !=
    0
) {
    RGB shl ((flags and COLOR_TABLE_SIZE_MASK) + 1)
} else {
    0
}

private fun probeGif(bytes: ByteArray): Dimensions? {
    if (bytes.size < GIF_HEADER_MIN) return null
    val width = bytes.u16le(6)
    val height = bytes.u16le(8)
    var at = 13 + colorTableBytes(bytes.u8(10))
    var frames = 0
    while (at < bytes.size) {
        when (bytes.u8(at)) {
            0x3b -> return if (frames > 0) Dimensions(width, height, frames > 1) else null

            0x21 -> at = skipSubBlocks(bytes, at + 2)

            0x2c -> {
                if (at + 10 > bytes.size) return null
                at += 10 + colorTableBytes(bytes.u8(at + 9)) + 1
                at = skipSubBlocks(bytes, at)
                frames += 1
            }

            else -> return null
        }
        if (at < 0) return null
    }
    return null
}

private const val WEBP_HEADER_MIN = 30
private const val WEBP_MASK = 0x3fff

private fun probeWebp(bytes: ByteArray): Dimensions? {
    if (bytes.size < WEBP_HEADER_MIN) return null
    // The RIFF size must fit in the file; a shorter file was cut.
    if (bytes.u32le(4) + 8 > bytes.size) return null
    return when (bytes.ascii(12, 16)) {
        "VP8 " ->
            if (bytes.u8(23) != 0x9d || bytes.u8(24) != 0x01 || bytes.u8(25) != 0x2a) {
                null
            } else {
                Dimensions(bytes.u16le(26) and WEBP_MASK, bytes.u16le(28) and WEBP_MASK, false)
            }

        "VP8L" ->
            if (bytes.u8(20) != 0x2f) {
                null
            } else {
                val bits = bytes.u32le(21)
                Dimensions(
                    ((bits and WEBP_MASK.toLong()) + 1).toInt(),
                    (((bits shr 14) and WEBP_MASK.toLong()) + 1).toInt(),
                    false,
                )
            }

        "VP8X" -> Dimensions(bytes.u24le(24) + 1, bytes.u24le(27) + 1, bytes.u8(20) and 0x02 != 0)

        else -> null
    }
}

private fun formatOf(bytes: ByteArray): ImageFormat? = when {
    bytes.startsWith(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a) -> ImageFormat.PNG
    bytes.startsWith(0xff, 0xd8, 0xff) -> ImageFormat.JPEG
    bytes.size >= 6 && bytes.ascii(0, 6).let { it == "GIF87a" || it == "GIF89a" } -> ImageFormat.GIF
    bytes.size >= 12 && bytes.ascii(0, 4) == "RIFF" && bytes.ascii(8, 12) == "WEBP" -> ImageFormat.WEBP
    else -> null
}

/**
 * Reads the type and the size of an image from its bytes, never from a name or a declared type. Only the headers are
 * read, so a file with absurd dimensions is refused without being decoded.
 */
fun probeImage(bytes: ByteArray): ProbeResult {
    if (bytes.size > MAX_IMAGE_BYTES) return ProbeResult(null, ProbeFailure.TOO_LARGE)
    val format = formatOf(bytes) ?: return ProbeResult(null, ProbeFailure.UNSUPPORTED)
    val found = when (format) {
        ImageFormat.PNG -> probePng(bytes)
        ImageFormat.JPEG -> probeJpeg(bytes)
        ImageFormat.GIF -> probeGif(bytes)
        ImageFormat.WEBP -> probeWebp(bytes)
    }
    return when {
        found == null || found.width < 1 || found.height < 1 -> ProbeResult(null, ProbeFailure.CORRUPT)
        found.width.toLong() * found.height > MAX_IMAGE_PIXELS -> ProbeResult(null, ProbeFailure.TOO_LARGE)
        else -> ProbeResult(ImageInfo(format, found.width, found.height, found.animated), null)
    }
}
