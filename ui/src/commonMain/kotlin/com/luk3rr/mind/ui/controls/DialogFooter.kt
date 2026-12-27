/*
 * Filename: DialogFooter.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.luk3rr.mind.ui.theme.Space

/**
 * The footer of a dialog that can also destroy what it shows: [destructive] stands alone on the left, the [actions]
 * that close or save stay together on the right. It goes in the `confirmButton` of the dialog, with no dismiss button.
 */
@Composable
fun DialogFooter(destructive: (@Composable () -> Unit)?, actions: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row { destructive?.invoke() }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            actions()
        }
    }
}
