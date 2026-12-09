/*
 * Filename: OriginalFiles.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.MissingOriginals
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail

/** Hands a file to the application the system opens it with. */
fun interface FileOpener {
    /** Whether the system accepted to open the file at this absolute path. */
    suspend fun open(path: String): Boolean
}

/** Opens the original file of a material. The screens name a material, never a path. */
internal class OriginalFiles(
    private val stores: OpenWorkspaces,
    private val resolve: suspend (workspaceId: Int, storedPath: String) -> String?,
    private val opener: FileOpener?,
) {
    val available: Boolean get() = opener != null

    private suspend fun find(input: MaterialIdInput): Result<String> = stores.reading(input.workspaceId) { store ->
        val material = store.material(input.id)
        if (material == null) {
            fail(ErrorCode.MATERIAL_NOT_FOUND, "Material não encontrado.")
        } else {
            resolve(input.workspaceId, material.storedPath)?.let { Result.Ok(it) }
                ?: fail(ErrorCode.FILE_MISSING, "O arquivo original não foi encontrado.")
        }
    }

    /** The materials of the workspace whose original is not on this device. */
    suspend fun missing(workspaceId: Int): Result<MissingOriginals> = stores.reading(workspaceId) { store ->
        val missing = store.materials().filter { resolve(workspaceId, it.storedPath) == null }
        Result.Ok(MissingOriginals(missing.map { it.id }))
    }

    suspend fun open(input: MaterialIdInput): Result<EmptyOutput> = when (val found = find(input)) {
        is Result.Fail -> found

        is Result.Ok ->
            if (opener?.open(found.data) == true) {
                Result.Ok(EmptyOutput())
            } else {
                fail(ErrorCode.OPEN_FAILED, "Não foi possível abrir o arquivo no aplicativo padrão do sistema.")
            }
    }
}
