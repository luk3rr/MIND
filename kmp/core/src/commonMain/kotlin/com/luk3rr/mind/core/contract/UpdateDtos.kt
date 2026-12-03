/*
 * Filename: contract/UpdateDtos.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.contract

import kotlinx.serialization.Serializable

private const val MAX_VERSION = 32

/** A published release: its version and the page that describes it. */
@Serializable
data class ReleaseInfo(val version: String, val url: String)

/** `update:state`; [available] is a newer release the person has not dismissed. */
@Serializable
data class UpdateState(val enabled: Boolean, val current: String, val available: ReleaseInfo?, val checkedAt: String?)

/**
 * `update:check` answer: [outcome] is `disabled`, `current`, `available` or `error`; [release] is the newer release
 * that exists, even when the person dismissed its notice.
 */
@Serializable
data class UpdateCheck(val outcome: String, val state: UpdateState, val release: ReleaseInfo?)

/** `update:setEnabled` input. */
@Serializable
data class UpdateEnabledInput(val enabled: Boolean)

/** `update:dismiss` input. */
@Serializable
data class UpdateDismissInput(val version: String) {
    init {
        require(version.length <= MAX_VERSION) { "version is at most $MAX_VERSION characters" }
    }
}
