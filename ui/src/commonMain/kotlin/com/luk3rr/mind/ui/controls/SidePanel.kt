/*
 * Filename: SidePanel.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.app.SystemBack
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private val SIDE_PANEL_WIDTH = 230.dp
private val ROOM_FOR_BOTH = 700.dp
private val INDENT = 14.dp
private val TAB_SHAPE = RoundedCornerShape(topStart = Corners.tab, topEnd = Corners.tab)
private const val SCRIM = 0.6f
private const val FOUND = 0.35f

/** Whether a side panel fits beside the content; with less room than this it opens over it, as a drawer. */
fun hasRoomForSidePanel(width: Dp): Boolean = width >= ROOM_FOR_BOTH

/**
 * The [panel] of a screen beside its [content] or, as an [overlay], over it; pressing outside of a panel that covers
 * the content asks to [dismiss] it.
 */
@Composable
fun SidePanelLayout(
    open: Boolean,
    overlay: Boolean,
    dismiss: () -> Unit,
    panel: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val sized = Modifier.width(SIDE_PANEL_WIDTH).fillMaxHeight()
    if (overlay) {
        Box(modifier) {
            content()
            if (open) {
                SystemBack(enabled = true, dismiss)
                val shade = LocalPalette.current.frame.copy(alpha = SCRIM)
                Box(Modifier.fillMaxSize().background(shade).clickable(onClick = dismiss))
                Box(sized) { panel() }
            }
        }
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            if (open) Box(sized) { panel() }
            Box(Modifier.weight(1f).fillMaxHeight()) { content() }
        }
    }
}

/**
 * The tabs at the top of a panel, as in the editor tabs of the frame: they sit in a bar of the frame color, and the
 * current one has the color of the panel under it, so it reads as joined to its content. [tags] names them for tests.
 */
@Composable
fun PanelTabs(titles: List<String>, selected: Int, tags: List<String>, onSelect: (Int) -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(TAB_SHAPE).background(palette.frame).padding(start = Space.xs, top = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        titles.forEachIndexed { index, title ->
            val current = selected == index
            Box(
                Modifier.weight(1f).clip(TAB_SHAPE).background(if (current) palette.panel else Color.Transparent)
                    .selectable(current, role = Role.Tab) { onSelect(index) }.testTag(tags[index])
                    .heightIn(min = TOUCH_TARGET).padding(horizontal = Space.s),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    title,
                    color = if (current) palette.text else palette.muted,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * A line of a panel that leads somewhere: its title, [level] steps in, and what is written at its end. [lead] is a
 * control of its own before the line, and the stretches [found] of the title are marked.
 */
@Suppress("LongParameterList") // the parts of a line of a panel
@Composable
fun PanelRow(
    title: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    level: Int = 0,
    end: String = "",
    found: List<IntRange> = emptyList(),
    lead: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(start = INDENT * level), verticalAlignment = Alignment.CenterVertically) {
        lead?.invoke()
        PanelEntry(selected, onClick, Modifier.weight(1f), tag) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                val cut = rememberCutText(title)
                NameTip(title, cut, Modifier.weight(1f)) {
                    Text(marked(title, found), maxLines = 2, overflow = TextOverflow.Ellipsis, onTextLayout = cut::read)
                }
                if (end.isNotEmpty()) Text(end, color = muted)
            }
        }
    }
}

@Composable
private fun marked(title: String, found: List<IntRange>): AnnotatedString {
    val mark = SpanStyle(background = MaterialTheme.colorScheme.primary.copy(alpha = FOUND))
    return AnnotatedString(title, found.map { AnnotatedString.Range(mark, it.first, it.last + 1) })
}

@Composable
private fun PanelEntry(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    tag: String,
    content: @Composable () -> Unit,
) {
    val fill = if (selected) LocalPalette.current.raised else Color.Transparent
    Box(
        modifier.clip(CONTROL_SHAPE).background(fill).clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }.testTag(tag).heightIn(min = TOUCH_TARGET)
            .padding(horizontal = Space.s, vertical = Space.xs),
        contentAlignment = Alignment.CenterStart,
    ) { content() }
}
