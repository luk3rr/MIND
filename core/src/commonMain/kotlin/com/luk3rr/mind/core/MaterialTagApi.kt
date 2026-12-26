/*
 * Filename: MaterialTagApi.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialTagsInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.library.LibraryService
import com.luk3rr.mind.core.library.MaterialTagService

/** The tags of the materials: `material:tag`. */
interface MaterialTagApi {
    /** Adds and takes away tags of materials; answers the library as it is then. */
    suspend fun changeTags(input: MaterialTagsInput): Result<MaterialList>
}

/** The tag channel over the open workspaces. */
internal class MaterialTagApiImpl(private val stores: OpenWorkspaces) : MaterialTagApi {
    private val tags = MaterialTagService(LibraryService())

    override suspend fun changeTags(input: MaterialTagsInput) =
        stores.writing(input.workspaceId) { tags.change(it, input.ids, input.add, input.remove) }
}
