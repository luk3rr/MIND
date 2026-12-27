/*
 * Filename: SideMenu.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.withLetters
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private val MENU_WIDTH = 216.dp
private val COLLAPSED_WIDTH = 56.dp
private val ICON = 18.dp
private val BRAND_ICON = 52.dp
private val COLLAPSED_BRAND_ICON = 40.dp
private val SELECTED_BAR = 3.dp

const val MENU_TOGGLE_TAG: String = "menu-toggle"

/** The entry that stays at the foot of the menu. */
private val FOOT = MenuEntry.CONFIGURACOES

/**
 * The menu at the side of a wide window: the icon of the app, the open workspace, the entries (which slide where the
 * window is too short for all of them) and, at the foot, the settings and the button that collapses it to icons.
 */
@Composable
internal fun SideMenu(
    selected: Section,
    onSelect: (Section) -> Unit,
    switcher: @Composable (Boolean) -> Unit,
    entries: List<MenuEntry> = MenuEntry.entries,
) {
    val appearance = LocalAppearance.current
    val collapsed = appearance?.menuCollapsed == true
    Column(
        Modifier.width(if (collapsed) COLLAPSED_WIDTH else MENU_WIDTH.withLetters()).fillMaxHeight()
            .background(LocalPalette.current.frame).padding(horizontal = Space.s, vertical = Space.m)
            .testTag(NAV_RAIL_TAG),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        BrandHeader(collapsed)
        switcher(collapsed)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            entries.filter { it != FOOT }.forEach { Entry(it, selected, collapsed, onSelect) }
        }
        Entry(FOOT, selected, collapsed, onSelect)
        if (appearance != null) {
            val label = if (collapsed) "Expandir menu" else "Recolher menu"
            val icon = if (collapsed) expandIcon else collapseIcon
            MenuRow(icon, label, collapsed, Modifier.testTag(MENU_TOGGLE_TAG).menuClick(false, appearance::toggleMenu))
        }
    }
}

/** The icon and the name of the app. */
@Composable
private fun BrandHeader(collapsed: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (collapsed) 0.dp else Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(Space.m),
    ) {
        LocalBrand.current.icon?.let {
            val size = if (collapsed) COLLAPSED_BRAND_ICON else BRAND_ICON
            Image(it, contentDescription = null, Modifier.size(size))
        }
        if (!collapsed) {
            Text("MIND", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun Entry(entry: MenuEntry, selected: Section, collapsed: Boolean, onSelect: (Section) -> Unit) {
    val current = MenuEntry.of(selected) == entry
    val modifier = Modifier.testTag("menu-${entry.name}").menuClick(current) { onSelect(entry.tabs.first().section) }
    MenuRow(iconOf(entry), entry.label, collapsed, modifier, current)
}

@Composable
private fun Modifier.menuClick(selected: Boolean, onClick: () -> Unit): Modifier =
    clip(RoundedCornerShape(Corners.control)).selectable(selected, role = Role.Tab, onClick = onClick)

/** One line of the menu: an icon and, while the menu is wide, a name. Collapsed, the name is read out instead. */
@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    collapsed: Boolean,
    modifier: Modifier,
    current: Boolean = false,
) {
    val palette = LocalPalette.current
    val ink = if (current) palette.text else palette.muted
    // The entry that is on the screen is raised and marked at its left edge.
    val mark = Modifier.drawBehind {
        if (current) drawRect(palette.accent, size = Size(SELECTED_BAR.toPx(), size.height))
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = TOUCH_TARGET + Space.xs)
            .background(if (current) palette.raised else Color.Transparent).then(mark)
            .padding(horizontal = Space.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = if (collapsed) label else null, Modifier.size(ICON), tint = ink)
        if (!collapsed) {
            Text(label, color = ink, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}
