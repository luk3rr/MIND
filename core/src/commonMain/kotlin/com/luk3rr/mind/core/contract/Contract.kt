/*
 * Filename: Contract.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.contract

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json

/** The version of the contract and the way its payloads are read. */
object Contract {
    /** The number of this version. */
    const val VERSION: Int = 2

    /** Unknown keys and loose types are refused. */
    private val strictJson =
        Json {
            ignoreUnknownKeys = false
            isLenient = false
            explicitNulls = true
        }

    /** A short label for diagnostic screens. */
    fun describe(): String = "contract v$VERSION"

    /** Decodes a payload; anything that breaks the schema or a rule becomes `VALIDATION_ERROR`. */
    fun <T> decode(strategy: DeserializationStrategy<T>, text: String): Result<T> = try {
        Result.Ok(strictJson.decodeFromString(strategy, text))
    } catch (
        @Suppress("SwallowedException") error: IllegalArgumentException,
    ) {
        fail(ErrorCode.VALIDATION_ERROR, INVALID_PAYLOAD)
    }

    private const val INVALID_PAYLOAD = "Dados inválidos."
}
