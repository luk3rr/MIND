/*
 * Filename: update/Version.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.update

import com.luk3rr.mind.core.text.trimJs

private const val PARTS = 3
private const val MAX_DIGITS = 6

internal data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version) =
        compareValuesBy(this, other, Version::major, Version::minor, Version::patch)

    override fun toString() = "$major.$minor.$patch"
}

private fun isNumber(part: String) = part.length in 1..MAX_DIGITS && part.all { it in '0'..'9' }

/** `v1.2.3`, `1.2.3` or `1.2.3-rc.1` (the suffix is ignored); `null` for anything else. */
internal fun parseVersion(text: String): Version? {
    val core = trimJs(text).removePrefix("v").substringBefore('-').substringBefore('+')
    val parts = core.split('.')
    if (parts.size != PARTS || !parts.all(::isNumber)) return null
    val (major, minor, patch) = parts.map(String::toInt)
    return Version(major, minor, patch)
}
