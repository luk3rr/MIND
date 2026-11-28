/*
 * Filename: CardMarkdown.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import com.hrm.markdown.renderer.Markdown
import com.hrm.markdown.renderer.MarkdownDefaults

private const val MATH_SIZE = 18

/** The text of a card (Markdown with LaTeX) in the colors of the Material theme, without its own scroll. */
@Composable
fun CardMarkdown(markdown: String, modifier: Modifier = Modifier) {
    Markdown(
        markdown = markdown,
        modifier = modifier,
        colors = MarkdownDefaults.material3Colors(),
        latexConfig = LatexConfig(fontSize = MATH_SIZE.sp, theme = LatexTheme.material3()),
        enableScroll = false,
    )
}
