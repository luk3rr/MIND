/*
 * Filename: PlanProgress.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.planning.Progress
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.core.planning.progress
import com.luk3rr.mind.ui.controls.SplitMeter
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

internal fun progressText(progress: Progress): String =
    "${progress.done} de ${progress.total} feitas · ${progress.doing} em andamento"

/** How far the tasks of a subject are, as a bar with its numbers. */
@Composable
internal fun SubjectProgress(subject: SubjectView) {
    val progress = subject.progress
    val muted = LocalPalette.current.muted
    Column(Modifier.testTag("progress-${subject.uid}"), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        if (progress.total == 0) {
            Text("sem tarefas", color = muted, style = MaterialTheme.typography.bodySmall)
        } else {
            val total = progress.total.toDouble()
            SplitMeter(progress.done / total, progress.doing / total)
            Text(progressText(progress), color = muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
