/*
 * Filename: CardTitle.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.luk3rr.mind.ui.theme.LocalPalette

/** The title of a card as plain text, with its identifier before it, for where only text fits. */
internal fun cardName(id: String?, title: String): String = if (id == null) title else "[$id] $title"

/** The title of a card with its identifier before it, greyed. */
internal fun cardTitle(id: String?, title: String, muted: Color, before: String = ""): AnnotatedString =
    buildAnnotatedString {
        append(before)
        if (id != null) withStyle(SpanStyle(color = muted)) { append("[$id] ") }
        append(title)
    }

@Composable
internal fun CardTitle(id: String?, title: String, style: TextStyle) {
    Text(cardTitle(id, title, LocalPalette.current.muted), style = style)
}
