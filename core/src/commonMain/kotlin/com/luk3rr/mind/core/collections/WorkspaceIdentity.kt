/*
 * Filename: collections/WorkspaceIdentity.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.planning.LinkedWorkspace

/** How the collections find the workspaces of this device by their identity across devices. */
internal interface WorkspaceIdentity {
    /** The identity of a workspace, given to it now when it has none (synchronization is not turned on by this). */
    suspend fun identify(workspaceId: Int): String

    /** The identity of a workspace; `null` when it has none, which gives it none. */
    suspend fun existing(workspaceId: Int): String?

    /** The workspaces of this device among those with the identities [wanted]. */
    suspend fun linked(wanted: Set<String>): Map<String, LinkedWorkspace>
}
