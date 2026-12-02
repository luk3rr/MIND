/*
 * Filename: PageReader.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.ingestion.Block
import com.luk3rr.mind.core.ingestion.Extraction
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.ingestion.blocksToSegments
import com.luk3rr.mind.core.ingestion.rowText
import com.luk3rr.mind.core.ingestion.squeeze
import net.dankito.readability4j.Readability4J
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.ByteArrayInputStream

private const val NO_TEXT = "Não foi possível extrair o texto principal da página (ela pode depender de JavaScript)."
private const val EMPTY = "A página não tem texto."
private const val SIMILAR = 0.75
private val NOT_WORD = Regex("[^A-Za-z0-9_]+")
private val HEADING = Regex("h([1-6])")
private val PARAGRAPHS = setOf("p", "li", "blockquote", "pre", "dt", "dd", "figcaption")
private val IGNORED = setOf("script", "style", "nav", "footer", "aside", "noscript")

/** Reads the block-level content of an HTML fragment in document order. */
private fun collect(element: Element, blocks: MutableList<Block>) {
    for (child in element.children()) {
        val tag = child.normalName()
        val heading = HEADING.matchEntire(tag)
        when {
            heading != null -> squeeze(child.wholeText()).takeIf { it.isNotEmpty() }?.let {
                blocks += Block.Heading(heading.groupValues[1].toInt(), it)
            }

            tag == "table" -> child.select("tr").forEach { row ->
                rowText(row.select("th, td").map { squeeze(it.wholeText()) })?.let { blocks += Block.Text(it) }
            }

            tag in PARAGRAPHS -> squeeze(child.wholeText()).takeIf { it.isNotEmpty() }?.let { blocks += Block.Text(it) }

            tag !in IGNORED -> collect(child, blocks)
        }
    }
}

private fun words(text: String) = text.lowercase().split(NOT_WORD).filter { it.isNotEmpty() }

/** Whether a heading says what the title already says, as Mozilla's Readability judges it. */
private fun repeats(title: String, heading: String): Boolean {
    val said = words(title).toSet()
    val tokens = words(heading)
    val length = tokens.joinToString(" ").length
    return length > 0 && 1.0 - tokens.filterNot { it in said }.joinToString(" ").length.toDouble() / length > SIMILAR
}

/** Leaves out the first main heading that repeats the title, which Readability4J keeps and Readability does not. */
private fun withoutRepeatedTitle(blocks: List<Block>, title: String?): List<Block> {
    val index = blocks.indexOfFirst {
        it is Block.Heading && it.level <= 2 && title != null && repeats(title, it.text)
    }
    return if (index < 0) blocks else blocks.filterIndexed { position, _ -> position != index }
}

/** Extracts the main text of a downloaded web page, split into sections by headings. */
internal fun readPage(bytes: ByteArray, progress: (Double, String) -> Unit): Extraction {
    // The charset the page declares is honoured; UTF-8 otherwise.
    val document = Jsoup.parse(ByteArrayInputStream(bytes), null, "")
    val pageTitle = document.title().trim().ifEmpty { null }
    val article = Readability4J("http://page.invalid/", document.outerHtml()).parse()
    val content = article.content?.trim().orEmpty()
    if (content.isEmpty()) throw ExtractionException(ErrorCode.EXTRACTION_FAILED, NO_TEXT)
    progress(1.0, "página lida")
    val blocks = mutableListOf<Block>()
    collect(Jsoup.parseBodyFragment(content).body(), blocks)
    val title = article.title?.trim()?.ifEmpty { null } ?: pageTitle
    val segments = blocksToSegments(withoutRepeatedTitle(blocks, title))
    if (segments.isEmpty()) throw ExtractionException(ErrorCode.EXTRACTION_FAILED, EMPTY)
    return Extraction(segments, title = title)
}
