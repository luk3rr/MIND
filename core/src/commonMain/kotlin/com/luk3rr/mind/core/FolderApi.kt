/*
 * Filename: FolderApi.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.FolderCreateInput
import com.luk3rr.mind.core.contract.FolderDeleteInput
import com.luk3rr.mind.core.contract.FolderRenameInput
import com.luk3rr.mind.core.contract.FolderView
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialMoveInput
import com.luk3rr.mind.core.contract.MaterialTagsInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.library.FolderService
import com.luk3rr.mind.core.library.LibraryService

/** The folders of the materials and their tags: `folder:create`, `rename`, `delete`, `material:move` and `tag`. */
interface FolderApi {
    suspend fun create(input: FolderCreateInput): Result<FolderView>

    suspend fun rename(input: FolderRenameInput): Result<FolderView>

    /** Deletes a folder; its materials go back to no folder. */
    suspend fun delete(input: FolderDeleteInput): Result<EmptyOutput>

    /** Moves materials to a folder, to a new one or out of any; answers the library as it is then. */
    suspend fun move(input: MaterialMoveInput): Result<MaterialList>

    /** Adds and takes away tags of materials; answers the library as it is then. */
    suspend fun changeTags(input: MaterialTagsInput): Result<MaterialList>
}

/** The folder channels over the open workspaces. */
internal class FolderApiImpl(private val stores: OpenWorkspaces) : FolderApi {
    private val folders = FolderService(LibraryService())

    override suspend fun create(input: FolderCreateInput) =
        stores.writing(input.workspaceId) { folders.create(it, input.name) }

    override suspend fun rename(input: FolderRenameInput) =
        stores.writing(input.workspaceId) { folders.rename(it, input.id, input.name) }

    override suspend fun delete(input: FolderDeleteInput) =
        stores.writing(input.workspaceId) { folders.delete(it, input.id) }

    override suspend fun move(input: MaterialMoveInput) =
        stores.writing(input.workspaceId) { folders.move(it, input.ids, input.folderId, input.newFolderName) }

    override suspend fun changeTags(input: MaterialTagsInput) =
        stores.writing(input.workspaceId) { folders.changeTags(it, input.ids, input.add, input.remove) }
}
