/*
 * Filename: ShellFrame.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.time.runTicker

/** From this width on the menu is a rail at the side (a desktop window); below it, a bar at the bottom (a tablet). */
val WIDE_LAYOUT: Dp = 840.dp

const val NAV_RAIL_TAG: String = "nav-rail"
const val NAV_BAR_TAG: String = "nav-bar"

/** Short enough for every section to be on the screen in the window the app opens with. */
private val SIDE_ENTRY = 48.dp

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
                SideMenu(sections, selected, onSelect)
                content(Modifier.weight(1f).padding(24.dp))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                content(Modifier.weight(1f).padding(16.dp))
                BottomMenu(sections, selected, onSelect)
            }
        }
    }
}

/** The menu at the side. It slides up and down where the window is too short for every section. */
@Composable
private fun SideMenu(sections: List<Section>, selected: Section, onSelect: (Section) -> Unit) {
    NavigationRail(Modifier.testTag(NAV_RAIL_TAG), header = { Text("MIND", Modifier.padding(12.dp)) }) {
        Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            sections.forEach { entry -> SideEntry(entry.label, entry == selected) { onSelect(entry) } }
        }
    }
}

/** One section of the side menu: its name, highlighted while it is the one on the screen. */
@Composable
private fun SideEntry(label: String, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.height(
            SIDE_ENTRY,
        ).selectable(selected, role = Role.Tab, onClick = onSelect).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            Modifier.background(if (selected) colors.secondaryContainer else Color.Transparent, CircleShape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/**
 * The menu at the bottom: tabs as wide as their names, which slide sideways, since the sections do not all fit a
 * narrow window and a name broken in the middle cannot be read.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BottomMenu(sections: List<Section>, selected: Section, onSelect: (Section) -> Unit) {
    // The tabs stay above the navigation bar of the system on a phone or tablet.
    val place = Modifier.windowInsetsPadding(NavigationBarDefaults.windowInsets).testTag(NAV_BAR_TAG)
    PrimaryScrollableTabRow(sections.indexOf(selected), place, edgePadding = 0.dp) {
        sections.forEach { entry ->
            Tab(
                entry == selected,
                { onSelect(entry) },
                text = { Text(entry.label, maxLines = 1) },
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
