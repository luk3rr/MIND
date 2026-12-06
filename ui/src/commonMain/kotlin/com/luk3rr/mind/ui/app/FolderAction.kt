/*
 * Filename: FolderAction.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.contract.FolderView

/** What the person is doing to the folders or to the materials they marked. */
internal sealed interface FolderAction {
    data object New : FolderAction

    data class Rename(val folder: FolderView) : FolderAction

    data class Delete(val folder: FolderView) : FolderAction

    /** Moves the materials [ids] to a folder. */
    data class Move(val ids: List<Int>) : FolderAction

    /** Changes the tags of the materials [ids]. */
    data class Tags(val ids: List<Int>) : FolderAction
}

/** "1 material", "4 materiais". */
internal fun materialsText(count: Int) = if (count == 1) "1 material" else "$count materiais"
