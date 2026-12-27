/*
 * Filename: CardMarkdown.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import com.hrm.codehigh.renderer.CodeDefaults
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import com.hrm.markdown.parser.MarkdownParserConfig
import com.hrm.markdown.renderer.Markdown
import com.hrm.markdown.renderer.MarkdownComponents
import com.hrm.markdown.renderer.MarkdownDefaults
import com.hrm.markdown.renderer.MarkdownInteractions
import com.hrm.markdown.renderer.MarkdownSoftBreakPolicy

private const val MATH_SIZE = 18
private const val HALF_LUMINANCE = 0.5f

/** The text a card shows in place of an image: the app is offline, so an image is never fetched. */
fun imagePlaceholder(alt: String): String = "[imagem: ${alt.trim().ifBlank { "sem descrição" }}]"

private val INLINE_IMAGE = Regex("""!\[([^\]]*)]\([^)]*\)""")
private val REFERENCE_IMAGE = Regex("""!\[([^\]]*)]\[[^\]]*]""")
private val HTML_IMAGE = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
private val ALT_ATTRIBUTE = Regex("""\balt\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)

/**
 * The Markdown with every image (inline, by reference or as HTML) replaced by the text that stands for it. The library
 * would fetch an image that is in the middle of a paragraph by itself, so nothing is left for it to fetch.
 */
fun withoutImages(markdown: String): String = markdown
    .replace(INLINE_IMAGE) { imagePlaceholder(it.groupValues[1]) }
    .replace(REFERENCE_IMAGE) { imagePlaceholder(it.groupValues[1]) }
    .replace(HTML_IMAGE) { imagePlaceholder(ALT_ATTRIBUTE.find(it.value)?.groupValues?.get(1).orEmpty()) }

private val WEB_LINK = Regex("""^(https?://|mailto:)""", RegexOption.IGNORE_CASE)

/** Whether a link of a written text may be handed to the system: only an address of the web or of e-mail. */
fun isWebLink(url: String): Boolean = WEB_LINK.containsMatchIn(url)

/**
 * The text of a card (Markdown with LaTeX) in the colors of the Material theme, without its own scroll. Images are not
 * loaded: the library would fetch a remote one from the network, so each image is shown as a short text instead. With
 * [keepLineBreaks] each line of the text is a line on the screen, as for a text written as plain notes.
 */
@Composable
fun CardMarkdown(
    markdown: String,
    modifier: Modifier = Modifier,
    keepLineBreaks: Boolean = false,
    /** Hears a click on a `<mark>` of the text, with its attributes and where it is in the window. */
    onMarkClick: ((Map<String, String>, Rect?) -> Unit)? = null,
) {
    val uriHandler = LocalUriHandler.current
    // Read at once: the library reads a string in the background, and a card that grows after it is shown moves the
    // buttons under it just as the person reaches for them.
    val document = remember(markdown) { MarkdownParserConfig.Default.newParser().parse(withoutImages(markdown)) }
    // The library picks the colors of code by the theme of the system, not by the one chosen in the app.
    val dark = MaterialTheme.colorScheme.background.luminance() < HALF_LUMINANCE
    Markdown(
        document = document,
        modifier = modifier,
        colors = MarkdownDefaults.material3Colors(),
        codeColors = if (dark) CodeDefaults.darkColors() else CodeDefaults.lightColors(),
        latexConfig = LatexConfig(fontSize = MATH_SIZE.sp, theme = LatexTheme.material3()),
        softBreakPolicy = if (keepLineBreaks) MarkdownSoftBreakPolicy.LineBreak else MarkdownSoftBreakPolicy.Space,
        enableScroll = false,
        interactions =
        MarkdownInteractions(
            // An address the system has no program for is left where it is.
            onLinkClick = { url -> if (isWebLink(url)) runCatching { uriHandler.openUri(url) } },
            onInlineElementClick = onMarkClick?.let { heard ->
                { event -> heard(event.attributes, event.anchorBoundsInWindow) }
            },
        ),
        components =
        MarkdownComponents(
            image = { data, imageModifier ->
                Text(
                    imagePlaceholder(data.altText),
                    imageModifier.testTag(IMAGE_PLACEHOLDER_TAG),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        ),
    )
}

/** Test tag of the text that stands for an image. */
const val IMAGE_PLACEHOLDER_TAG: String = "image-placeholder"
