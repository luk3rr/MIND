/*
 * Filename: IdSource.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Where the random identifiers come from (a pre-test round, a workspace folder); tests fix them. */
fun interface IdSource {
    /** A new identifier, a lowercase UUID with hyphens. */
    fun newId(): String
}

/** Identifiers that nobody can guess: the UUIDs the TypeScript core makes with `randomUUID()`. */
@OptIn(ExperimentalUuidApi::class)
object RandomIds : IdSource {
    override fun newId(): String = Uuid.random().toString()
}
