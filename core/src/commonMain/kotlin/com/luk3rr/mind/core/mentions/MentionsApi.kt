/*
 * Filename: mentions/MentionsApi.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mentions

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail

/** The things a description can mention, above the workspaces. */
interface MentionsApi {
    /** Everything that can be mentioned now; reads every workspace of the folder. */
    suspend fun index(): Result<MentionIndex> = Result.Ok(MentionIndex())

    /** The mention of a target, giving its workspace an identity when it has none yet. */
    suspend fun link(target: MentionTarget): Result<Mention> = target.ref?.let { Result.Ok(Mention(it, target.name)) }
        ?: fail(ErrorCode.VALIDATION_ERROR, "Não é possível ligar este material aqui.")
}

/** For cores that have nothing to mention. */
internal object NoMentions : MentionsApi
