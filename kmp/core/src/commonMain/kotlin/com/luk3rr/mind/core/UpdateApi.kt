/*
 * Filename: UpdateApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.UpdateCheck
import com.luk3rr.mind.core.contract.UpdateDismissInput
import com.luk3rr.mind.core.contract.UpdateEnabledInput
import com.luk3rr.mind.core.contract.UpdateState
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.update.KEY_DISMISSED
import com.luk3rr.mind.core.update.KEY_ENABLED
import com.luk3rr.mind.core.update.UpdateService
import com.luk3rr.mind.core.workspaces.WorkspaceRegistry

/** Opens a web page in the browser of the system, when the platform can. */
fun interface LinkOpener {
    /** Whether the system accepted to open [url]. */
    suspend fun browse(url: String): Boolean
}

/** The notice of new versions: `update:*`. Installing stays manual. */
interface UpdateApi {
    suspend fun state(): Result<UpdateState>

    /** Looks for a newer release; without [force] (the automatic check) it does nothing when turned off. */
    suspend fun check(force: Boolean): Result<UpdateCheck>

    suspend fun setEnabled(input: UpdateEnabledInput): Result<UpdateState>

    /** "Not now": hides the notice of this version; a later one shows it again. */
    suspend fun dismiss(input: UpdateDismissInput): Result<UpdateState>

    /** Opens the page of the release on offer. */
    suspend fun openRelease(): Result<EmptyOutput>
}

internal class UpdateApiImpl(
    private val stores: OpenWorkspaces,
    private val registry: WorkspaceRegistry,
    private val service: UpdateService,
    private val links: LinkOpener?,
) : UpdateApi {
    override suspend fun state() = stores.withApp { Result.Ok(service.state(it)) }

    override suspend fun check(force: Boolean) = stores.withApp { Result.Ok(service.check(it, force)) }

    private suspend fun save(key: String, value: String): Result<UpdateState> = registry.changing { store ->
        store.put(key, value)
        Result.Ok(service.state(store))
    }

    private suspend fun AppWritableStore.put(key: String, value: String) = write { saveSetting(key, value) }

    override suspend fun setEnabled(input: UpdateEnabledInput) = save(KEY_ENABLED, if (input.enabled) "1" else "0")

    override suspend fun dismiss(input: UpdateDismissInput) = save(KEY_DISMISSED, input.version)

    override suspend fun openRelease(): Result<EmptyOutput> {
        // The address comes from the checked release, never from the screen.
        val url = service.release()?.url
        return when {
            url == null || links == null -> fail(ErrorCode.OPEN_FAILED, "Não há uma nova versão para abrir.")
            !links.browse(url) -> fail(ErrorCode.OPEN_FAILED, "Não foi possível abrir a página da nova versão.")
            else -> Result.Ok(EmptyOutput())
        }
    }
}
