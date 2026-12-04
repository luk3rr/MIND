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

/** Making, renaming and removing workspaces: `workspace:create`, `rename` and `delete`. */
interface WorkspacesApi {
    /** A new workspace with an empty database; needs a data folder that is the app's own copy. */
    suspend fun create(input: WorkspaceCreateInput): Result<WorkspaceInfo>

    suspend fun rename(input: WorkspaceRenameInput): Result<WorkspaceInfo>

    /** Removes the workspace and its folder; the screen asks before calling it. */
    suspend fun delete(input: WorkspaceDeleteInput): Result<EmptyOutput>
}
