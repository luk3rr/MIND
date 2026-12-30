/*
 * Filename: Select.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.app.openIcon

private val LONGEST_VALUE = 320.dp
private const val DISABLED = 0.5f

/**
 * The box of a choice among many: what is chosen, in a sunken box with an arrow down, so that it is not mistaken for a
 * button that acts.
 */
@Composable
fun SelectBox(
    title: String,
    current: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val cut = rememberCutText(current)
    NameTip("$title: $current", cut) {
        Row(
            modifier.clip(CONTROL_SHAPE).background(colors.surface).border(1.dp, colors.outline, CONTROL_SHAPE)
                .clickable(enabled = enabled, role = Role.DropdownList, onClick = onOpen).heightIn(min = TOUCH_TARGET)
                .alpha(if (enabled) 1f else DISABLED).padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // One text, so that it is read out, and found, as "Tipo: Todos".
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.onSurfaceVariant)) { append("$title: ") }
                    append(current)
                },
                Modifier.widthIn(max = LONGEST_VALUE),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = cut::read,
            )
            Icon(openIcon, contentDescription = null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
        }
    }
}
