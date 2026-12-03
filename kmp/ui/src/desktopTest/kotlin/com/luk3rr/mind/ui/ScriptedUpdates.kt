/*
 * Filename: ScriptedUpdates.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.UpdateApi
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ReleaseInfo
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.UpdateCheck
import com.luk3rr.mind.core.contract.UpdateDismissInput
import com.luk3rr.mind.core.contract.UpdateEnabledInput
import com.luk3rr.mind.core.contract.UpdateState
import com.luk3rr.mind.core.contract.fail

internal val NEWER = ReleaseInfo("1.2.0", "https://github.com/luk3rr/MIND/releases/tag/v1.2.0")

/** The notice of new versions with a release that appears when [published] is set and a check runs. */
class ScriptedUpdates : UpdateApi {
    var published: ReleaseInfo? = null
    var offline = false

    /** The refusal of writing the setting, like in a folder that was not claimed. */
    var refusal: String? = null
    var openRefusal: String? = null
    val calls = mutableListOf<String>()

    private var state = UpdateState(true, "1.0.0", null, null)

    override suspend fun state(): Result<UpdateState> = Result.Ok(state)

    override suspend fun check(force: Boolean): Result<UpdateCheck> {
        calls += "check $force"
        if (offline) return Result.Ok(UpdateCheck("error", state, null))
        state = state.copy(available = published, checkedAt = "2026-03-10T15:00:00.000Z")
        return Result.Ok(UpdateCheck(if (published == null) "current" else "available", state, published))
    }

    private fun write(edit: () -> Unit): Result<UpdateState> {
        refusal?.let { return fail(ErrorCode.VALIDATION_ERROR, it) }
        edit()
        return Result.Ok(state)
    }

    override suspend fun setEnabled(input: UpdateEnabledInput) = write {
        calls += "enabled ${input.enabled}"
        state = state.copy(enabled = input.enabled)
    }

    override suspend fun dismiss(input: UpdateDismissInput) = write {
        calls += "dismiss ${input.version}"
        state = state.copy(available = null)
    }

    override suspend fun openRelease(): Result<EmptyOutput> {
        calls += "open"
        return openRefusal?.let { fail(ErrorCode.OPEN_FAILED, it) } ?: Result.Ok(EmptyOutput())
    }
}
