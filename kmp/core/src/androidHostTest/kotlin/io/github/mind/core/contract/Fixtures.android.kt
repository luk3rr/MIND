/*
 * Filename: Fixtures.android.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package io.github.mind.core.contract

private object FixtureAnchor

actual fun readFixture(path: String): String =
    checkNotNull(FixtureAnchor::class.java.getResource("/parity/$path")) {
        "missing fixture $path"
    }.readText()
