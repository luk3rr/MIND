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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.LocalFrameColors

private val MENU_WIDTH = 220.dp
private val COLLAPSED_WIDTH = 68.dp
private val ENTRY_HEIGHT = 40.dp
private val ICON = 20.dp
private val BRAND_ICON = 56.dp
private val SMALL_BRAND_ICON = 36.dp

const val MENU_TOGGLE_TAG: String = "menu-toggle"

/** The sections that stay at the foot of the menu. */
private val FOOT = setOf(Section.CONFIGURACOES, Section.DISPOSITIVOS)

/**
 * The menu at the side of a wide window: the icon of the app, the open workspace, the sections (which slide where the
 * window is too short for all of them) and, at the foot, the settings and the button that collapses it to icons.
 */
@Composable
internal fun SideMenu(
    sections: List<Section>,
    selected: Section,
    onSelect: (Section) -> Unit,
    switcher: @Composable (Boolean) -> Unit,
) {
    val appearance = LocalAppearance.current
    val collapsed = appearance?.menuCollapsed == true
    Column(
        Modifier.width(if (collapsed) COLLAPSED_WIDTH else MENU_WIDTH).fillMaxHeight()
            .background(LocalFrameColors.current.menu).padding(horizontal = 10.dp, vertical = 12.dp)
            .testTag(NAV_RAIL_TAG),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BrandHeader(collapsed)
        switcher(collapsed)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            sections.filter { it !in FOOT }.forEach { SectionEntry(it, selected, collapsed, onSelect) }
        }
        sections.filter { it in FOOT }.forEach { SectionEntry(it, selected, collapsed, onSelect) }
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
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LocalBrand.current.icon?.let {
            Image(
                it,
                contentDescription = null,
                Modifier.size(if (collapsed) SMALL_BRAND_ICON else BRAND_ICON).clip(RoundedCornerShape(14.dp)),
            )
        }
        if (!collapsed) {
            Text(
                "MIND",
                color = LocalFrameColors.current.menuInk,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
private fun SectionEntry(section: Section, selected: Section, collapsed: Boolean, onSelect: (Section) -> Unit) {
    val current = section == selected
    MenuRow(iconOf(section), section.label, collapsed, Modifier.menuClick(current) { onSelect(section) }, current)
}

@Composable
private fun Modifier.menuClick(selected: Boolean, onClick: () -> Unit): Modifier =
    clip(RoundedCornerShape(10.dp)).selectable(selected, role = Role.Tab, onClick = onClick)

/** One line of the menu: an icon and, while the menu is wide, a name. Collapsed, the name is read out instead. */
@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    collapsed: Boolean,
    modifier: Modifier,
    current: Boolean = false,
) {
    val colors = LocalFrameColors.current
    Row(
        modifier.fillMaxWidth().heightIn(min = ENTRY_HEIGHT)
            .background(if (current) colors.menuActive else Color.Transparent).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = if (collapsed) label else null, Modifier.size(ICON), tint = colors.menuInk)
        if (!collapsed) {
            Text(label, color = colors.menuInk, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}
