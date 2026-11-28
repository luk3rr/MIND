/*
 * Filename: Contract.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package io.github.mind.core.contract

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json

/** Shared vocabulary between the Electron app and the multiplatform app. */
object Contract {
    /** Mirrors `CONTRACT_VERSION` of the TypeScript core; changes are additive while both exist. */
    const val VERSION: Int = 2

    /** Unknown keys and loose types are refused, like the strict schemas of the TypeScript core. */
    private val strictJson =
        Json {
            ignoreUnknownKeys = false
            isLenient = false
            explicitNulls = true
        }

    /** A short label for diagnostic screens. */
    fun describe(): String = "contract v$VERSION"

    /** Decodes a payload; anything that breaks the schema or a rule becomes `VALIDATION_ERROR`. */
    fun <T> decode(
        strategy: DeserializationStrategy<T>,
        text: String,
    ): Result<T> =
        try {
            Result.Ok(strictJson.decodeFromString(strategy, text))
        } catch (
            @Suppress("SwallowedException") error: IllegalArgumentException,
        ) {
            fail(ErrorCode.VALIDATION_ERROR, INVALID_PAYLOAD)
        }

    private const val INVALID_PAYLOAD = "Dados inválidos."
}
