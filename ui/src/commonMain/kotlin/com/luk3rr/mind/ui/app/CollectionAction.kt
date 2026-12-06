/*
 * Filename: CollectionAction.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.collections.CollectionView
import com.luk3rr.mind.core.contract.WorkspaceInfo

/** What the person is doing to the collections. */
internal sealed interface CollectionAction {
    data object New : CollectionAction

    data class Rename(val collection: CollectionView) : CollectionAction

    data class Delete(val collection: CollectionView) : CollectionAction

    /** Choosing the collections a workspace is in. */
    data class Assign(val workspace: WorkspaceInfo) : CollectionAction
}
