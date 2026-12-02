/*
 * Filename: generation/Numbers.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import kotlin.math.abs

private const val MANTISSA_BITS = 52
private const val EXPONENT_MASK = 0x7ffL
private const val MANTISSA_MASK = (1L shl MANTISSA_BITS) - 1
private const val EXPONENT_OFFSET = 1075
private const val BASE = 10
private const val GROUP = 3

/** A non-negative decimal number as its digits, the last [scale] of them after the point. */
private class Decimal(val digits: String, val scale: Int) {
    /** Rounded half up to [decimals] places, as the integer digits and the fraction digits. */
    fun rounded(decimals: Int): Pair<String, String> {
        val padded = digits.padStart(scale + 1, '0') + "0".repeat(maxOf(decimals - scale, 0))
        val places = maxOf(scale, decimals)
        val keep = padded.length - (places - decimals)
        var kept = padded.substring(0, keep)
        if (keep < padded.length && padded[keep] >= '5') kept = increment(kept)
        return kept.dropLast(decimals).trimStart('0').ifEmpty { "0" } to kept.takeLast(decimals)
    }
}

private fun increment(digits: String): String {
    val at = digits.indexOfLast { it != '9' }
    return if (at < 0) {
        "1" + "0".repeat(digits.length)
    } else {
        digits.substring(0, at) + (digits[at] + 1) + "0".repeat(digits.length - at - 1)
    }
}

private fun times(digits: IntArray, size: Int, factor: Int): Int {
    var carry = 0
    var length = size
    for (index in 0 until length) {
        val product = digits[index] * factor + carry
        digits[index] = product % BASE
        carry = product / BASE
    }
    while (carry > 0) {
        digits[length++] = carry % BASE
        carry /= BASE
    }
    return length
}

private const val MAX_DIGITS = 1200

/** The exact value of the binary number, which is what `toFixed` rounds. */
private fun exact(value: Double): Decimal {
    val bits = abs(value).toBits()
    val exponent = ((bits ushr MANTISSA_BITS) and EXPONENT_MASK).toInt()
    val mantissa = if (exponent == 0) bits and MANTISSA_MASK else (bits and MANTISSA_MASK) or (1L shl MANTISSA_BITS)
    val power = maxOf(exponent, 1) - EXPONENT_OFFSET
    val digits = IntArray(MAX_DIGITS)
    var size = 0
    mantissa.toString().reversed().forEach { digits[size++] = it - '0' }
    // m * 2^-n is m * 5^n / 10^n, so every factor is a whole number.
    repeat(abs(power)) { size = times(digits, size, if (power > 0) 2 else BASE / 2) }
    return Decimal((size - 1 downTo 0).joinToString("") { digits[it].toString() }, maxOf(-power, 0))
}

/** The shortest digits that give the number back, which is what `toLocaleString` rounds. */
private fun shortest(value: Double): Decimal {
    val text = abs(value).toString()
    val mantissa = text.substringBefore('E')
    val shift = text.substringAfter('E', "0").toInt()
    val fraction = mantissa.substringAfter('.', "")
    val digits = mantissa.substringBefore('.') + fraction
    val scale = fraction.length - shift
    return if (scale >= 0) Decimal(digits, scale) else Decimal(digits + "0".repeat(-scale), 0)
}

private fun isNegative(value: Double) = value.toBits() < 0

/** Like `Number(value.toFixed(decimals))`. */
internal fun roundedTo(value: Double, decimals: Int): Double {
    val (whole, fraction) = exact(value).rounded(decimals)
    val magnitude = "$whole.${fraction.ifEmpty { "0" }}".toDouble()
    return if (value < 0) -magnitude else magnitude
}

/** A number in Brazilian format with a fixed count of decimals (`11.576,25`). */
internal fun formatNumber(value: Double, decimals: Int): String {
    val (whole, fraction) = shortest(value).rounded(decimals)
    val grouped = whole.reversed().chunked(GROUP).joinToString(".").reversed()
    val sign = if (isNegative(value)) "-" else ""
    return sign + grouped + if (decimals > 0) ",$fraction" else ""
}
