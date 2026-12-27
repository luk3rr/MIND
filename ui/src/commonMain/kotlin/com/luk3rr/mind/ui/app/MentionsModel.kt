/*
 * Filename: MentionsModel.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.mentions.Mention
import com.luk3rr.mind.core.mentions.MentionIndex
import com.luk3rr.mind.core.mentions.MentionTarget
import com.luk3rr.mind.core.mentions.MentionsApi

/** What can be mentioned, as of the last time it was read; [index] is `null` until the first read. */
class MentionsModel(private val api: MentionsApi) {
    var index: MentionIndex? by mutableStateOf(null)
        private set

    suspend fun refresh() {
        (api.index() as? Result.Ok)?.let { index = it.data }
    }

    /** The mention to write for a target; `null` when it cannot be linked. */
    suspend fun link(target: MentionTarget): Mention? {
        val mention = (api.link(target) as? Result.Ok)?.data
        if (mention != null && target.ref == null) refresh()
        return mention
    }
}
