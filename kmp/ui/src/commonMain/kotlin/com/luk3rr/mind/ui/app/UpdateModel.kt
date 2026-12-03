/*
 * Filename: UpdateModel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.UpdateDismissInput
import com.luk3rr.mind.core.contract.UpdateEnabledInput
import com.luk3rr.mind.core.contract.UpdateState
import kotlinx.coroutines.delay

private const val FIRST_CHECK_MS = 10_000L
private const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L

/**
 * How a platform offers the notice of new versions; [automatic] also looks for one shortly after the start and then
 * once a day, which only an installed app should do.
 */
data class UpdateNotices(
    val automatic: Boolean,
    val firstCheckMs: Long = FIRST_CHECK_MS,
    val intervalMs: Long = CHECK_INTERVAL_MS,
)

/** The notices of new versions of the app that is showing; `null` where the platform does not offer them. */
internal val LocalUpdates = compositionLocalOf<UpdateModel?> { null }

/** The notice of a new version and its setting. */
class UpdateModel(private val core: CoreApi) {
    var state: UpdateState? by mutableStateOf(null)
        private set

    /** What the last check asked by the person found. */
    var message: String? by mutableStateOf(null)
        private set
    var checking by mutableStateOf(false)
        private set

    /** Why the page of the release did not open, or the setting was not saved. */
    var error: String? by mutableStateOf(null)
        private set

    /** Reads the setting and what is known and, when automatic, keeps looking while the app runs. */
    suspend fun run(notices: UpdateNotices) {
        load()
        if (!notices.automatic) return
        delay(notices.firstCheckMs)
        while (true) {
            (core.updates.check(false) as? Result.Ok)?.let { state = it.data.state }
            delay(notices.intervalMs)
        }
    }

    private suspend fun load() = take(core.updates.state())

    private fun take(result: Result<UpdateState>) {
        when (result) {
            is Result.Ok -> {
                state = result.data
                error = null
            }

            is Result.Fail -> error = result.error.message
        }
    }

    suspend fun checkNow() {
        checking = true
        message = "Verificando…"
        val result = core.updates.check(true)
        checking = false
        val found = (result as? Result.Ok)?.data
        if (found != null) state = found.state
        message = when {
            found == null || found.outcome == "error" ->
                "Não foi possível verificar agora. Confira a conexão e tente de novo."

            else -> found.release?.let { "Há uma nova versão: ${it.version}." } ?: "Você está na versão mais recente."
        }
    }

    suspend fun setEnabled(enabled: Boolean) = take(core.updates.setEnabled(UpdateEnabledInput(enabled)))

    /** "Not now": the notice goes away even when the folder cannot remember it. */
    suspend fun later() {
        val version = state?.available?.version ?: return
        when (val result = core.updates.dismiss(UpdateDismissInput(version))) {
            is Result.Ok -> take(result)
            is Result.Fail -> state = state?.copy(available = null)
        }
    }

    suspend fun openRelease() {
        error = (core.updates.openRelease() as? Result.Fail)?.error?.message
    }
}
