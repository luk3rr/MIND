/*
 * Filename: Contract.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package io.github.mind.core.contract

/** Shared vocabulary between the Electron app and the multiplatform app. */
object Contract {
    /** Mirrors `CONTRACT_VERSION` of the TypeScript core; changes are additive while both exist. */
    const val VERSION: Int = 2

    /** A short label for diagnostic screens. */
    fun describe(): String = "contract v$VERSION"
}
