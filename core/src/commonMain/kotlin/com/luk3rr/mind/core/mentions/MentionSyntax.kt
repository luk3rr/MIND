/*
 * Filename: mentions/MentionSyntax.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mentions

/** What a mention can point to; [wire] is the word of its address. */
enum class MentionKind(val wire: String) {
    MATERIAL("material"),
    BOOK("book"),
    CARD("card"),
    SUBJECT("subject"),
    ;

    /** Whether what it points to may have pages: a book, or a material that is a PDF. */
    val paged: Boolean get() = this == MATERIAL || this == BOOK
}

/**
 * The thing a mention points to, by identifiers that are the same on every device and survive renaming and moving.
 * A material also needs the identity of its workspace ([workspaceUid]).
 */
data class MentionRef(val kind: MentionKind, val uid: String, val workspaceUid: String? = null)

/**
 * A mention as it is written: what it points to, the name it had when it was last saved and, for a book or a material,
 * the page it cites.
 */
data class Mention(val ref: MentionRef, val label: String, val page: Int? = null)

/** A mention found in a text, taking the characters [start] (inclusive) to [end] (exclusive). */
data class FoundMention(val start: Int, val end: Int, val mention: Mention)

private const val SCHEME = "mind://"
private const val PAGE = "page"
private const val HEX = 16
private const val BYTE = 0xFF

/** The length of a percent-encoded byte, `%XX`. */
private const val ENCODED = 3
private const val PLAIN = "._~:-"
private const val ESCAPED = "\\[]*_`~<>"

/**
 * A mention in the Markdown of a description: a link with its own scheme, `[@Name](mind://card/<uid>)`, which other
 * readers of Markdown show as a link with the last known name. A cited page is an empty link right after it,
 * `[](mind://page/12)`: versions that do not know it still read the mention, and it shows nothing when rendered.
 */
object MentionSyntax {
    private val LINK = Regex(
        """\[@?((?:\\.|[^\\\[\]\n])*)]\(mind://([a-z]+)/([^()\s]+)\)(?:\[]\(mind://$PAGE/([^()\s]*)\))?""",
    )
    private val CODE = Regex("""(?m)^(```|~~~)[\s\S]*?(^\1|\z)|(`+)[^\n]*?\3""")

    fun uri(ref: MentionRef): String {
        val path = listOfNotNull(ref.workspaceUid, ref.uid).joinToString("/") { encode(it) }
        return "$SCHEME${ref.kind.wire}/$path"
    }

    fun parseUri(uri: String): MentionRef? {
        if (!uri.startsWith(SCHEME)) return null
        val parts = uri.removePrefix(SCHEME).split('/')
        val kind = MentionKind.entries.firstOrNull { it.wire == parts.first() } ?: return null
        val ids = parts.drop(1).map { decode(it) ?: return null }
        return when {
            ids.any { it.isEmpty() } -> null
            kind == MentionKind.MATERIAL && ids.size == 2 -> MentionRef(kind, ids[1], ids[0])
            kind != MentionKind.MATERIAL && ids.size == 1 -> MentionRef(kind, ids[0])
            else -> null
        }
    }

    fun markdown(mention: Mention): String {
        val page = mention.page?.takeIf { it > 0 && mention.ref.kind.paged }
        val mark = page?.let { "[]($SCHEME$PAGE/$it)" }.orEmpty()
        return "[@${escape(mention.label)}](${uri(mention.ref)})$mark"
    }

    /** The mentions of a text, in order; what is written as code is left as it is. */
    fun find(text: String): List<FoundMention> {
        val code = CODE.findAll(text).map { it.range }.toList()
        return LINK.findAll(text).filter { match -> code.none { match.range.first in it } }.mapNotNull { match ->
            val (label, kind, path) = match.destructured
            val mark = match.groupValues.last()
            val ref = parseUri("$SCHEME$kind/$path") ?: return@mapNotNull null
            val page = mark.toIntOrNull()?.takeIf { it > 0 && ref.kind.paged }
            FoundMention(match.range.first, match.range.last + 1, Mention(ref, unescape(label), page))
        }.toList()
    }

    /** The text with each mention replaced by what [with] says; `null` keeps it as it is written. */
    fun replace(text: String, with: (FoundMention) -> String?): String {
        val result = StringBuilder()
        var from = 0
        for (found in find(text)) {
            val new = with(found) ?: continue
            result.append(text, from, found.start).append(new)
            from = found.end
        }
        return result.append(text.substring(from)).toString()
    }

    /** The text with the names of its mentions brought up to date; a name that is not known stays. */
    fun relabel(text: String, name: (MentionRef) -> String?): String = replace(text) { found ->
        name(found.mention.ref)?.takeIf { it != found.mention.label }?.let { markdown(found.mention.copy(label = it)) }
    }

    /** The text without one mention, and without the space it leaves doubled. */
    fun remove(text: String, found: FoundMention): String {
        val before = text.substring(0, found.start)
        val after = text.substring(found.end)
        val doubled = (before.isEmpty() || before.last() == ' ' || before.last() == '\n') && after.startsWith(' ')
        return before + if (doubled) after.drop(1) else after
    }

    private fun escape(label: String): String = buildString {
        for (char in label.replace('\n', ' ')) {
            if (char in ESCAPED) append('\\')
            append(char)
        }
    }

    private fun unescape(label: String): String = label.replace(Regex("""\\(.)"""), "$1")

    private fun encode(part: String): String = buildString {
        for (byte in part.encodeToByteArray()) {
            val char = byte.toInt().toChar()
            if (byte >= 0 && (char.isLetterOrDigit() || char in PLAIN)) {
                append(char)
            } else {
                append('%').append((byte.toInt() and BYTE).toString(HEX).uppercase().padStart(2, '0'))
            }
        }
    }

    private fun decode(part: String): String? {
        val bytes = mutableListOf<Byte>()
        var at = 0
        while (at < part.length) {
            if (part[at] == '%') {
                val value = part.substring(at + 1, minOf(at + ENCODED, part.length)).toIntOrNull(HEX) ?: return null
                bytes.add(value.toByte())
                at += ENCODED
            } else {
                part[at].toString().encodeToByteArray().forEach { bytes.add(it) }
                at++
            }
        }
        return bytes.toByteArray().decodeToString()
    }
}
