/*
 * Filename: Result.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package io.github.mind.core.contract

import kotlinx.serialization.Serializable

/** One field of a payload that broke a rule. */
@Serializable
data class FieldError(
    val field: String,
    val message: String,
)

/** What the person (or the screen) learns from a failure; the message is safe to show. */
@Serializable
data class ErrorInfo(
    val code: ErrorCode,
    val message: String,
    val fields: List<FieldError>? = null,
)

/**
 * The answer of every use case. `Ok` carries the data and optional warnings (a Kotlin-only
 * addition, see the contract document); `Fail` carries the stable error.
 */
sealed interface Result<out T> {
    data class Ok<out T>(
        val data: T,
        val warnings: List<String> = emptyList(),
    ) : Result<T>

    data class Fail(
        val error: ErrorInfo,
    ) : Result<Nothing>
}

/** Shortcut for a failure with a code and a message. */
fun fail(
    code: ErrorCode,
    message: String,
    fields: List<FieldError>? = null,
): Result.Fail = Result.Fail(ErrorInfo(code, message, fields))
