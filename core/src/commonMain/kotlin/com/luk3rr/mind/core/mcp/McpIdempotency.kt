/*
 * Filename: McpIdempotency.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

internal const val IDEMPOTENCY_WINDOW_MS = 10 * 60 * 1000L
private const val MAX_KEPT = 200
private const val MAX_KEY = 128

/** What a key was first used for and what the call answered. */
internal class KeptAnswer(val tool: String, val arguments: JsonObject, val text: String, val expiresAtMs: Long)

/** What a key finds. */
internal sealed interface KeyLookup {
    data object Fresh : KeyLookup

    /** The same call was made before: the answer is the first one. */
    class Replay(val answer: KeptAnswer) : KeyLookup

    /** The key was used for another call. */
    data object Conflict : KeyLookup
}

/**
 * The answers of the writes made with an idempotency key, kept in memory for ten minutes (the oldest go first when
 * there are many). Restarting the app forgets them. The callers hold a lock around lookup, call and [keep].
 */
internal class McpIdempotency(private val nowMs: () -> Long) {
    private val kept = LinkedHashMap<String, KeptAnswer>()

    fun lookup(key: String, tool: String, arguments: JsonObject): KeyLookup {
        val now = nowMs()
        kept.entries.removeAll { it.value.expiresAtMs <= now }
        val found = kept[key] ?: return KeyLookup.Fresh
        return if (found.tool == tool && found.arguments == arguments) KeyLookup.Replay(found) else KeyLookup.Conflict
    }

    fun keep(key: String, tool: String, arguments: JsonObject, text: String) {
        kept.remove(key)
        kept[key] = KeptAnswer(tool, arguments, text, nowMs() + IDEMPOTENCY_WINDOW_MS)
        while (kept.size > MAX_KEPT) kept.remove(kept.keys.first())
    }

    companion object {
        /** Whether [key] is a text a client may use as a key. */
        fun valid(key: String): Boolean = key.isNotBlank() && key.length <= MAX_KEY
    }
}

/** `dryRun` and `idempotencyKey`, taken out of the arguments of a write. */
internal class WriteControls(val arguments: JsonObject, val dryRun: Boolean, val key: String?) {
    companion object {
        fun of(given: JsonObject): Result<WriteControls> {
            val dry = given[DRY_RUN]?.let { (it as? JsonPrimitive)?.booleanOrNull }
            val key = given[IDEMPOTENCY_KEY]?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            val problem = when {
                DRY_RUN in given && dry == null -> "dryRun must be true or false."

                IDEMPOTENCY_KEY in given && (key == null || !McpIdempotency.valid(key)) ->
                    "idempotencyKey must be a text of 1 to 128 characters."

                else -> null
            }
            return if (problem != null) {
                fail(ErrorCode.VALIDATION_ERROR, problem)
            } else {
                Result.Ok(WriteControls(JsonObject(given - DRY_RUN - IDEMPOTENCY_KEY), dry ?: false, key))
            }
        }
    }
}
