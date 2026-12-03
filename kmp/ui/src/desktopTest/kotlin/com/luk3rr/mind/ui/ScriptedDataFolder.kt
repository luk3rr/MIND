/*
 * Filename: ScriptedDataFolder.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.DataFolderApi
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail

/** A data folder that is empty when [empty] is set, until the app starts from zero in it. */
class ScriptedDataFolder(var empty: Boolean = false) : DataFolderApi {
    var started = 0
    var refusal: String? = null

    override suspend fun isEmpty() = empty

    override suspend fun start(): Result<EmptyOutput> {
        refusal?.let { return fail(ErrorCode.OPEN_FAILED, it) }
        started += 1
        empty = false
        return Result.Ok(EmptyOutput())
    }
}
