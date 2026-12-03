/*
 * Filename: SectionTabs.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** The tabs over a screen that shares its menu entry with others; nothing where the screen is alone in it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SectionTabs(sections: List<Section>, selected: Section, onSelect: (Section) -> Unit) {
    val tabs = MenuEntry.of(selected).tabs.filter { it.section in sections }
    if (tabs.size < 2) return
    SecondaryScrollableTabRow(
        tabs.indexOfFirst { it.section == selected },
        containerColor = Color.Transparent,
        edgePadding = 0.dp,
    ) {
        tabs.forEach { tab ->
            Tab(
                tab.section == selected,
                { onSelect(tab.section) },
                Modifier.testTag("tab-${tab.section.name}"),
                text = { Text(tab.label, style = MaterialTheme.typography.titleSmall, maxLines = 1) },
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
