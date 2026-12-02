/*
 * Filename: workspaces/WorkspaceNames.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.workspaces

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.text.collapseSpaces

private const val MAX_NAME_LENGTH = 80

/** Turns text into its canonical form (NFKC); each platform brings its own, since common code has none. */
fun interface TextNormalizer {
    fun nfkc(text: String): String

    /** The canonical decomposition (NFD), where an accented letter becomes the letter and its mark. */
    fun nfd(text: String): String = text

    companion object {
        /** Leaves the text as it is: for tests that do not look at the key. */
        val None = TextNormalizer { it }
    }
}

/** A workspace name as it is shown, and the key that says two names are the same. */
internal data class WorkspaceName(val name: String, val key: String)

/** Cleans a name (spaces collapsed) and checks it; the key ignores case and compatibility forms of letters. */
internal fun normalizeName(raw: String, normalizer: TextNormalizer): Result<WorkspaceName> {
    val name = collapseSpaces(raw)
    return when {
        name.isEmpty() ->
            fail(
                ErrorCode.VALIDATION_ERROR,
                "O nome do workspace não pode ser vazio.",
                listOf(FieldError("name", "Informe um nome.")),
            )

        name.length > MAX_NAME_LENGTH ->
            fail(
                ErrorCode.VALIDATION_ERROR,
                "O nome pode ter no máximo $MAX_NAME_LENGTH caracteres.",
                listOf(FieldError("name", "No máximo $MAX_NAME_LENGTH caracteres.")),
            )

        else -> Result.Ok(WorkspaceName(name, normalizer.nfkc(name).lowercase()))
    }
}
