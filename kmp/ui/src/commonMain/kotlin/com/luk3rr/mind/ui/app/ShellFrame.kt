/*
 * Filename: ShellFrame.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.time.runTicker

/** From this width on the menu is a rail at the side (a desktop window); below it, a bar at the bottom (a tablet). */
val WIDE_LAYOUT: Dp = 840.dp

const val NAV_RAIL_TAG: String = "nav-rail"
const val NAV_BAR_TAG: String = "nav-bar"

/** The menu around the screen: a rail at the side or a bar at the bottom, by the width. */
@Composable
internal fun ShellFrame(
    sections: List<Section>,
    selected: Section,
    onSelect: (Section) -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= WIDE_LAYOUT) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail(Modifier.testTag(NAV_RAIL_TAG), header = { Text("MIND", Modifier.padding(12.dp)) }) {
                    sections.forEach { entry ->
                        NavigationRailItem(entry == selected, { onSelect(entry) }, icon = {}, label = {
                            Text(entry.label)
                        })
                    }
                }
                content(Modifier.weight(1f).padding(24.dp))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                content(Modifier.weight(1f).padding(16.dp))
                NavigationBar(Modifier.testTag(NAV_BAR_TAG)) {
                    sections.forEach { entry ->
                        NavigationBarItem(entry == selected, { onSelect(entry) }, icon = {}, label = {
                            Text(entry.label)
                        })
                    }
                }
            }
        }
    }
}

/** While the app may write, the study timer pauses without focus, looks for idleness and saves as it goes. */
@Composable
internal fun KeepTimer(core: CoreApi, workspaceId: Int, enabled: Boolean, focused: () -> Boolean) {
    PauseTimerWhenFocusIsLost(core, workspaceId, enabled, focused)
    LaunchedEffect(enabled, workspaceId) {
        if (enabled) core.time.runTicker(workspaceId)
    }
}
