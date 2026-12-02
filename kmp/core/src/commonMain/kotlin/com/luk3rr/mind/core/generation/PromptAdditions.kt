/*
 * Filename: generation/PromptAdditions.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.llm.Message

/** Adds [note] to the system message of a prompt. */
private fun addToSystem(messages: List<Message>, note: String) =
    messages.map { if (it.role == "system") it.copy(content = it.content + note) else it }

/** The person sees only the item, never the excerpt, so the item has to make sense on its own. */
internal fun withSelfContained(messages: List<Message>) = addToSystem(messages, SELF_CONTAINED_RULES)

internal fun withSelfContainedJudge(messages: List<Message>) = addToSystem(messages, SELF_CONTAINED_JUDGE)

/** Tells the model which topic labels already exist, so it reuses one whenever the item fits. */
internal fun withKnownTopics(messages: List<Message>, names: List<String>): List<Message> {
    if (names.isEmpty()) return messages
    val note = "\n\nTopic labels that already exist. Set `topic` to one of them, written exactly as shown, " +
        "whenever the item fits it; create a new label only when none fits:\n" + names.joinToString("\n") { "- $it" }
    return messages.mapIndexed { index, message ->
        if (index == messages.lastIndex &&
            message.role == "user"
        ) {
            message.copy(content = message.content + note)
        } else {
            message
        }
    }
}
