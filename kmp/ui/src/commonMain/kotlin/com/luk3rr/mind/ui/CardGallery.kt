/*
 * Filename: CardGallery.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import com.hrm.markdown.renderer.Markdown
import com.hrm.markdown.renderer.MarkdownDefaults

private const val MATH_SIZE = 18

/** Test tag of the gallery list. */
const val GALLERY_TAG: String = "gallery"

/** Renders the reference cards, one under the other, with the Markdown and LaTeX engine. */
@Composable
fun CardGallery(cards: List<ReferenceCard> = REFERENCE_CARDS) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(cards) { card ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(card.title, style = MaterialTheme.typography.labelLarge)
                    Markdown(
                        markdown = card.markdown,
                        colors = MarkdownDefaults.material3Colors(),
                        latexConfig = LatexConfig(fontSize = MATH_SIZE.sp, theme = LatexTheme.material3()),
                        enableScroll = false,
                    )
                }
            }
        }
    }
}
