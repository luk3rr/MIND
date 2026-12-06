/*
 * Filename: collections/CollectionName.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.planning.Refused
import com.luk3rr.mind.core.store.CollectionRow
import com.luk3rr.mind.core.text.trimJs

internal const val MAX_COLLECTION_NAME = 80

private const val NO_NAME = "Dê um nome à coleção."
private const val TOO_LONG = "Use até $MAX_COLLECTION_NAME caracteres."
private const val TAKEN = "Já existe uma coleção com esse nome."

/** The name of a collection: trimmed, from 1 to 80 characters, and not the name of another live one. */
internal object CollectionName {
    /** The name to keep, or a refusal; [except] is the collection being renamed, which may keep its own name. */
    fun checked(raw: String, others: List<CollectionRow>, except: String? = null): String {
        val name = trimJs(raw)
        val problem = when {
            name.isEmpty() -> NO_NAME
            name.length > MAX_COLLECTION_NAME -> TOO_LONG
            others.any { !it.deleted && it.uid != except && it.name.lowercase() == name.lowercase() } -> TAKEN
            else -> return name
        }
        throw Refused(fail(ErrorCode.VALIDATION_ERROR, problem, listOf(FieldError("name", problem))))
    }
}
