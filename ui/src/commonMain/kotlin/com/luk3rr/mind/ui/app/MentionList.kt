/*
 * Filename: MentionList.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.luk3rr.mind.core.mentions.MentionKind
import com.luk3rr.mind.core.mentions.MentionTarget
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private val LIST_WIDTH = 440.dp
private val LIST_HEIGHT = 280.dp
private val KIND_WIDTH = 68.dp

private val MentionKind.label: String
    get() = when (this) {
        MentionKind.MATERIAL -> "Material"
        MentionKind.BOOK -> "Livro"
        MentionKind.CARD -> "Card"
        MentionKind.SUBJECT -> "Assunto"
    }

/**
 * The list under the cursor of what can be mentioned. It never takes the focus, so what is typed keeps going to the
 * description; the keys that move and choose are the field's.
 */
@Composable
internal fun MentionList(at: Offset, targets: List<MentionTarget>, chosen: Int, pick: (MentionTarget) -> Unit) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(Corners.control)
    Popup(offset = at.round(), properties = PopupProperties(focusable = false)) {
        Surface(
            Modifier.width(LIST_WIDTH).border(1.dp, palette.line, shape).testTag("mention-list"),
            shape = shape,
            color = palette.raised,
        ) {
            val scroll = rememberScrollState()
            val row = remember { IntArray(1) }
            LaunchedEffect(chosen, targets) { scroll.animateScrollTo(chosen * row[0]) }
            Column(Modifier.heightIn(max = LIST_HEIGHT).verticalScroll(scroll)) {
                if (targets.isEmpty()) {
                    Text("Nada encontrado.", Modifier.padding(Space.m), color = palette.muted)
                }
                targets.forEachIndexed { index, target ->
                    val fill = if (index == chosen) palette.line else palette.raised
                    Row(
                        Modifier.fillMaxWidth().background(fill).clickable(role = Role.Button) { pick(target) }
                            .heightIn(min = TOUCH_TARGET).padding(horizontal = Space.s)
                            .onSizeChanged { row[0] = it.height }.testTag("mention-option-$index"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                    ) {
                        Box(
                            Modifier.width(KIND_WIDTH).border(1.dp, palette.muted, shape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(target.kind.label, style = MaterialTheme.typography.labelSmall, color = palette.muted)
                        }
                        Text(target.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            target.where,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
