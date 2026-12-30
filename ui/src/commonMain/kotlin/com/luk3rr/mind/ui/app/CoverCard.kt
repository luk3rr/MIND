/*
 * Filename: CoverCard.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.ContextMenuArea
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.NameTip
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.rememberCutText
import com.luk3rr.mind.ui.controls.withLetters
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.Space

private val CARD_WIDTH = 170.dp
private const val COVER_RATIO = 0.7f

/**
 * As many covers in a line as the width takes, wider as the letters grow, and never less than two, so a narrow phone
 * does not show one.
 */
@Composable
internal fun coverColumns(): GridCells {
    val cardWidth = CARD_WIDTH.withLetters()
    return remember(cardWidth) { CoverColumns(cardWidth) }
}

/** Every column has the same width, to the pixel: a wider one would have a taller cover, and so a taller card. */
private class CoverColumns(private val cardWidth: Dp) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val count = maxOf(2, availableSize / cardWidth.roundToPx())
        return List(count) { (availableSize - spacing * (count - 1)) / count }
    }
}

/** What a cover shows: the picture or, while there is none, the first letter of [title]. */
internal class CoverFace(val title: String, val picture: ImageBitmap?, val tag: String, val titleTag: String? = null)

/**
 * The card of a thing with a cover, the same for materials and books: cover, title in two lines, [subtitle],
 * [state] (a `Pill`, when there is something to say), [details] and "Mais" with [actions], which the right button and
 * a long touch open too. [tap] is what a click on the card does, and [overlay] goes over the cover. Every card of a
 * grid has the same height: what each one says takes the same room with or without a text.
 */
@Composable
internal fun CoverCard(
    face: CoverFace,
    actions: List<MenuAction>,
    menuTag: String,
    modifier: Modifier,
    tap: Modifier,
    subtitle: @Composable () -> Unit,
    state: @Composable () -> Unit,
    overlay: @Composable BoxScope.() -> Unit = {},
    details: @Composable ColumnScope.() -> Unit = {},
) {
    ContextMenuArea {
        Card(modifier) {
            Column(tap.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Box {
                    Cover(face)
                    overlay()
                }
                val cut = rememberCutText(face.title)
                NameTip(face.title, cut) {
                    Text(
                        face.title,
                        face.titleTag?.let { Modifier.testTag(it) } ?: Modifier,
                        style = MaterialTheme.typography.titleSmall,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = cut::read,
                    )
                }
                subtitle()
                Box {
                    // The room of a pill is kept without one.
                    Pill(" ", MaterialTheme.colorScheme.surface, Modifier.alpha(0f).clearAndSetSemantics {})
                    state()
                }
                details()
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.s), horizontalArrangement = Arrangement.End) {
                ActionMenu(actions, menuTag)
            }
        }
    }
}

/** The discreet line under the title: the kind of a material, the author of a book. */
@Composable
internal fun CoverSubtitle(text: String, modifier: Modifier = Modifier) {
    val cut = rememberCutText(text)
    NameTip(text, cut) {
        Text(
            text,
            modifier,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = cut::read,
        )
    }
}

@Composable
private fun Cover(face: CoverFace) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).clip(RoundedCornerShape(Corners.panel))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val shown = face.picture
        if (shown != null) {
            Image(
                shown,
                contentDescription = "Capa de ${face.title}",
                modifier = Modifier.fillMaxWidth().testTag(face.tag),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
            )
        } else {
            Text(
                face.title.firstOrNull()?.uppercase().orEmpty(),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
