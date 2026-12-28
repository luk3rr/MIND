/*
 * Filename: mentions/MentionEditing.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mentions

/** A text being edited, with its selection ([start] to [end]; equal for a cursor). */
data class EditedText(val text: String, val start: Int, val end: Int = start)

/** What was typed after an `@` that opens the list of things to mention; [at] is where the `@` is. */
data class MentionQuery(val at: Int, val text: String)

/** What was typed after the `@`, apart from the page asked for at its end, as in `grammar:12`. */
data class PagedQuery(val name: String, val page: Int?)

private const val MAX_QUERY = 60
private val PAGE_SUFFIX = Regex("""^(.*?)\s*:\s*(\d{0,6})$""")

/** The rules that make a mention one block while the text around it is typed. */
object MentionEditing {
    /**
     * What an edit from [old] to [new] really does: the cursor never stops inside a mention, and a mention touched by
     * the edit is changed as a whole.
     */
    fun edit(old: EditedText, new: EditedText): EditedText {
        val mentions = MentionSyntax.find(old.text)
        return when {
            mentions.isEmpty() -> new

            old.text == new.text ->
                new.copy(start = snap(mentions, old.start, new.start), end = snap(mentions, old.end, new.end))

            else -> changed(mentions, old, new)
        }
    }

    private fun changed(mentions: List<FoundMention>, old: EditedText, new: EditedText): EditedText {
        val cursor = minOf(new.start, new.end)
        val shortest = minOf(old.text.length, new.text.length)
        var prefix = 0
        while (prefix < minOf(shortest, cursor) && old.text[prefix] == new.text[prefix]) prefix++
        var suffix = 0
        while (
            suffix < minOf(shortest - prefix, new.text.length - cursor) &&
            old.text[old.text.length - 1 - suffix] == new.text[new.text.length - 1 - suffix]
        ) {
            suffix++
        }
        val to = old.text.length - suffix
        val typed = new.text.substring(prefix, new.text.length - suffix)
        val inside = mentions.firstOrNull { prefix == to && prefix > it.start && prefix < it.end }
        val touched = mentions.filter { it.start < to && prefix < it.end }
        return when {
            inside != null -> replaced(old.text, inside.end, inside.end, typed)
            touched.none { prefix > it.start || to < it.end } -> new
            else -> replaced(old.text, minOf(prefix, touched.first().start), maxOf(to, touched.last().end), typed)
        }
    }

    private fun replaced(text: String, from: Int, to: Int, typed: String) =
        EditedText(text.substring(0, from) + typed + text.substring(to), from + typed.length)

    /** A cursor asked inside a mention goes to its other side when it came from one of them, else to the nearest. */
    private fun snap(mentions: List<FoundMention>, was: Int, asked: Int): Int {
        val inside = mentions.firstOrNull { asked > it.start && asked < it.end } ?: return asked
        return when {
            was <= inside.start -> inside.end
            was >= inside.end -> inside.start
            asked - inside.start < inside.end - asked -> inside.start
            else -> inside.end
        }
    }

    /**
     * The `@` being typed at the cursor, or `null`: it starts a word, is on the same line, and what follows does not
     * start with a space.
     */
    fun query(text: String, cursor: Int): MentionQuery? {
        if (cursor !in 1..text.length) return null
        val at = text.lastIndexOf('@', cursor - 1)
        if (at < 0 || cursor - at - 1 > MAX_QUERY) return null
        val typed = text.substring(at + 1, cursor)
        val startsWord = at == 0 || !text[at - 1].isLetterOrDigit()
        val plainText = '\n' !in typed && !typed.startsWith(' ')
        val inMention = MentionSyntax.find(text).any { at >= it.start && at < it.end }
        return MentionQuery(at, typed).takeIf { startsWord && plainText && !inMention }
    }

    /** Splits the `:12` typed at the end of a query; a `:` still without digits is left out of the name. */
    fun paged(query: String): PagedQuery {
        val match = PAGE_SUFFIX.find(query) ?: return PagedQuery(query, null)
        val (name, page) = match.destructured
        return PagedQuery(name, page.toIntOrNull()?.takeIf { it > 0 })
    }

    /** The text with one mention written again as [mention]. */
    fun change(text: String, found: FoundMention, mention: Mention): String =
        text.substring(0, found.start) + MentionSyntax.markdown(mention) + text.substring(found.end)

    /** The text with the `@` and what was typed after it replaced by the mention, followed by a space. */
    fun insert(text: String, query: MentionQuery, mention: Mention): EditedText {
        val link = MentionSyntax.markdown(mention)
        val after = text.substring(query.at + 1 + query.text.length)
        val space = if (after.startsWith(' ')) "" else " "
        val result = text.substring(0, query.at) + link + space + after
        return EditedText(result, query.at + link.length + 1)
    }
}
