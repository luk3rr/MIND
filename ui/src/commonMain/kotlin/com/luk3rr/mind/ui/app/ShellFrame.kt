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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.time.runTicker
import com.luk3rr.mind.ui.theme.LocalPalette

/** From this width on the menu is a rail at the side (a desktop window); below it, a bar at the bottom (a tablet). */
val WIDE_LAYOUT: Dp = 840.dp

const val NAV_RAIL_TAG: String = "nav-rail"
const val NAV_BAR_TAG: String = "nav-bar"

/** What a wide window has around the screens besides the menu. */
internal class ShellChrome(
    /** The open workspace, at the top of the menu; it gets whether the menu is collapsed. */
    val switcher: @Composable (Boolean) -> Unit,
    val statusBar: @Composable () -> Unit,
)

/** What a wide window has around the screens: the open workspace on the menu and the status bar. */
internal fun chromeOf(model: AppModel, workspace: WorkspaceInfo, core: CoreApi, models: ShellModels, sync: SyncBar?) =
    ShellChrome(
        switcher = { collapsed -> WorkspaceMenu(model, workspace, collapsed) },
        statusBar = { StatusBar(core, workspace.id, models.configuracoes, enabled = !model.readOnly, sync) },
    )

/**
 * The menu around the screen: in a wide window a menu at the side and a status bar under everything; below that width,
 * a bar of sections at the bottom. [content] gets whether the window is wide.
 */
@Composable
internal fun ShellFrame(
    selected: Section,
    onSelect: (Section) -> Unit,
    chrome: ShellChrome,
    /** The entries of the menu this device has: the Acervo is left out where there is no catalog of books. */
    entries: List<MenuEntry> = MenuEntry.entries,
    /** Nothing around the content: the reading mode. */
    bare: Boolean = false,
    content: @Composable (Modifier, Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= WIDE_LAYOUT) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f)) {
                    if (!bare) {
                        SideMenu(selected, onSelect, chrome.switcher, entries)
                        VerticalDivider()
                    }
                    content(Modifier.weight(1f), true)
                }
                if (!bare) {
                    HorizontalDivider()
                    chrome.statusBar()
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                content(Modifier.weight(1f), false)
                if (!bare) BottomMenu(selected, onSelect, entries)
            }
        }
    }
}

/**
 * The menu at the bottom: tabs as wide as their names, which slide sideways where they do not all fit a narrow window,
 * since a name broken in the middle cannot be read.
 */
@Composable
private fun BottomMenu(selected: Section, onSelect: (Section) -> Unit, entries: List<MenuEntry>) {
    // The tabs stay above the navigation bar of the system on a phone or tablet.
    val place = Modifier.windowInsetsPadding(NavigationBarDefaults.windowInsets).testTag(NAV_BAR_TAG)
    val current = MenuEntry.of(selected)
    PrimaryScrollableTabRow(
        entries.indexOf(current).coerceAtLeast(0),
        place,
        containerColor = LocalPalette.current.frame,
        edgePadding = 0.dp,
    ) {
        entries.forEach { entry ->
            Tab(
                entry == current,
                { onSelect(entry.tabs.first().section) },
                Modifier.testTag("menu-${entry.name}"),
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
