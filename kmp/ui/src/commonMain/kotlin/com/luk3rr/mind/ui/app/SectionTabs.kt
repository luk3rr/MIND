/*
 * Filename: SectionTabs.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private val SHAPE = RoundedCornerShape(topStart = Corners.tab, topEnd = Corners.tab)
private val TAB_PADDING = 18.dp

/**
 * The tabs over a screen that shares its menu entry with others, like those of an editor: the one on the screen has
 * the color of the screen. Nothing where the screen is alone in its entry.
 */
@Composable
internal fun SectionTabs(sections: List<Section>, selected: Section, onSelect: (Section) -> Unit) {
    val tabs = MenuEntry.of(selected).tabs.filter { it.section in sections }
    if (tabs.size < 2) return
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().background(palette.frame).horizontalScroll(rememberScrollState())
            .padding(start = Space.s, top = Space.xs),
    ) {
        tabs.forEach { tab ->
            val current = tab.section == selected
            Box(
                Modifier.clip(SHAPE).background(if (current) palette.background else Color.Transparent)
                    .selectable(current, role = Role.Tab) { onSelect(tab.section) }
                    .heightIn(min = TOUCH_TARGET + Space.xs).padding(horizontal = TAB_PADDING)
                    .testTag("tab-${tab.section.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    tab.label,
                    color = if (current) palette.text else palette.muted,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
            }
        }
    }
}
