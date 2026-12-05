/*
 * Filename: PlanBackupParts.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** The menu of the backup of the planning; nothing where the device cannot name a file. */
@Composable
internal fun PlanBackupMenu(model: PlanningModel) {
    val save = LocalBackupSaver.current ?: return
    val scope = rememberCoroutineScope()
    val idle = !model.backup.busy && !model.saving
    ActionMenu(
        listOf(MenuAction("Exportar backup", "plan-export", idle) { scope.launch { model.backup.export(save) } }),
        "plan-more",
    )
}

/** What the last backup of the planning did, or why it was refused. */
@Composable
internal fun PlanBackupNotices(backup: PlanBackupActions) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        backup.notice?.let { Notice(it, LocalPalette.current.success, Modifier.testTag("plan-backup-notice")) }
        backup.problem?.let { Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("plan-backup-error")) }
    }
}
