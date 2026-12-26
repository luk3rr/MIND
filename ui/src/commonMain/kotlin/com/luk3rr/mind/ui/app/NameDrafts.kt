/*
 * Filename: NameDrafts.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.ui.controls.OutlinedTextField
import kotlinx.coroutines.launch

/**
 * The names being edited in a list, by identifier: only what was typed and not saved yet. A name is saved when its
 * field is left and when the dialog closes.
 */
internal class NameDrafts(private val rename: suspend (uid: String, name: String) -> Boolean) {
    private val typed = mutableStateMapOf<String, String>()

    fun text(uid: String, saved: String): String = typed[uid] ?: saved

    fun type(uid: String, text: String) {
        typed[uid] = text
    }

    /** Saves the name typed for one item; `false` when it was refused, and it stays in the field. */
    suspend fun save(uid: String, saved: String): Boolean {
        val name = typed[uid] ?: return true
        val done = name == saved || rename(uid, name)
        if (done) typed.remove(uid)
        return done
    }

    /** Saves what was typed for [items] (identifier and saved name); `false` at the first name refused. */
    suspend fun saveAll(items: List<Pair<String, String>>): Boolean = items.all { (uid, saved) -> save(uid, saved) }
}

@Composable
internal fun NameField(drafts: NameDrafts, uid: String, saved: String, tag: String, enabled: Boolean) {
    val scope = rememberCoroutineScope()
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(
        drafts.text(uid, saved),
        { drafts.type(uid, it) },
        Modifier.fillMaxWidth().testTag(tag).onFocusChanged {
            if (focused && !it.isFocused) scope.launch { drafts.save(uid, saved) }
            focused = it.isFocused
        },
        enabled = enabled,
        singleLine = true,
        onConfirm = { scope.launch { drafts.save(uid, saved) } },
    )
}
