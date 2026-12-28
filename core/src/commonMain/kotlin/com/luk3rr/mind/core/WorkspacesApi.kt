/*
 * Filename: WorkspacesApi.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceRenameInput

/** Making, renaming, archiving and removing workspaces. */
interface WorkspacesApi {
    /** A new workspace with an empty database; needs a data folder that is the app's own copy. */
    suspend fun create(input: WorkspaceCreateInput): Result<WorkspaceInfo>

    suspend fun rename(input: WorkspaceRenameInput): Result<WorkspaceInfo>

    /**
     * What [create] (no [id]) or [rename] would save as the name, or why they would refuse it; changes nothing.
     */
    suspend fun checkName(name: String, id: Int? = null): Result<String>

    /** Takes the workspace out of the lists, keeping everything it has; it syncs to the other devices. */
    suspend fun archive(id: Int): Result<WorkspaceInfo>

    /** Brings an archived workspace back to the lists. */
    suspend fun restore(id: Int): Result<WorkspaceInfo>

    /** Removes the workspace and its folder; the screen asks before calling it. */
    suspend fun delete(input: WorkspaceDeleteInput): Result<EmptyOutput>
}
