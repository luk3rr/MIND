/*
 * Filename: MentionViews.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.round
import com.luk3rr.mind.core.mentions.FoundMention
import com.luk3rr.mind.core.mentions.Mention
import com.luk3rr.mind.core.mentions.MentionEditing
import com.luk3rr.mind.core.mentions.MentionStatus
import com.luk3rr.mind.core.mentions.MentionSyntax
import com.luk3rr.mind.core.mentions.MentionTarget
import com.luk3rr.mind.ui.CardMarkdown
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.MenuList
import com.luk3rr.mind.ui.theme.Palette

private const val TINT = 0.18f
private const val MARK_INDEX = "data-mention"
private const val MARKDOWN_PUNCTUATION = "\\[]*_`~"
private const val RGB = 0xFFFFFF
private const val HEX = 16
private const val HEX_DIGITS = 6

/** Opens what a mention points to; [windows] says whether it can go to a window of its own. */
class MentionOpener(val windows: Boolean, val open: (MentionTarget, page: Int?, inWindow: Boolean) -> Unit)

/** `null` where the things mentioned cannot be reached. */
internal val LocalMentionOpener = staticCompositionLocalOf<MentionOpener?> { null }

/** How a mention looks now: what it is called, its colors, and whether it leads nowhere. */
internal class MentionLook(val name: String, val ink: Color, val fill: Color, val broken: Boolean)

internal fun MentionsModel.look(mention: Mention, palette: Palette): MentionLook {
    val resolved = index?.resolve(mention.ref)
    val ink = when (resolved?.status) {
        MentionStatus.MISSING -> palette.danger
        MentionStatus.FOUND -> palette.accent
        else -> palette.muted
    }
    return MentionLook(
        "@" + (resolved?.target?.name ?: mention.label) + pageLabel(mention.page),
        ink,
        lerp(palette.panel, ink, TINT),
        resolved?.status == MentionStatus.MISSING,
    )
}

/** How a cited page follows a name; nothing without one. */
internal fun pageLabel(page: Int?): String = page?.let { " · p. $it" }.orEmpty()

/** What can be done with a mention: open what it points to, or take it out when there is nothing to open. */
internal class MentionActions(val title: String?, val actions: List<MenuAction>)

internal fun MentionsModel.actionsOf(
    mention: Mention,
    opener: MentionOpener?,
    remove: () -> Unit,
    setPage: () -> Unit,
): MentionActions {
    val resolved = index?.resolve(mention.ref) ?: return MentionActions(null, emptyList())
    val take = MenuAction("Remover menção", "mention-remove", destructive = true, run = remove)
    val target = resolved.target
    return when {
        resolved.status == MentionStatus.MISSING -> MentionActions("Não encontrado neste aparelho", listOf(take))

        resolved.status == MentionStatus.UNREADABLE || target == null ->
            MentionActions("Não é possível ler agora", listOf(take))

        opener == null -> MentionActions(null, emptyList())

        else -> MentionActions(
            null,
            listOfNotNull(
                MenuAction("Abrir", "mention-open") { opener.open(target, mention.page, false) },
                MenuAction("Abrir em nova janela", "mention-open-window") { opener.open(target, mention.page, true) }
                    .takeIf { opener.windows && target.paged },
                MenuAction("Definir página…", "mention-page", run = setPage).takeIf { target.paged },
            ),
        )
    }
}

/** The menu of a mention, open where it was asked for, relative to the box this is composed in. */
@Composable
internal fun MentionMenu(at: Offset, actions: MentionActions, close: () -> Unit) {
    if (actions.actions.isEmpty()) return
    Box(Modifier.offset { at.round() }) { MenuList(actions.actions, actions.title, close = close) }
}

/** The description as it looks, with each mention as a mark that opens its menu; [changed] takes one out. */
@Composable
internal fun MentionMarkdown(mentions: MentionsModel, text: String, changed: (String) -> Unit) {
    val palette = com.luk3rr.mind.ui.theme.LocalPalette.current
    val opener = LocalMentionOpener.current
    val found = remember(text) { MentionSyntax.find(text) }
    var asked by remember(text) { mutableStateOf<Pair<Int, Offset>?>(null) }
    var paging by remember(text) { mutableStateOf<FoundMention?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var next = 0
    val marked = MentionSyntax.replace(text) {
        markOf(mentions.look(it.mention, palette), next++)
    }
    Box(Modifier.onGloballyPositioned { origin = it.positionInWindow() }) {
        CardMarkdown(marked, keepLineBreaks = true) { attributes, bounds ->
            val index = attributes[MARK_INDEX]?.toIntOrNull()
            if (index != null) asked = index to (bounds?.let { it.bottomLeft - origin } ?: Offset.Zero)
        }
        asked?.let { (index, at) ->
            val chosen = found.getOrNull(index) ?: return@let
            val actions = mentions.actionsOf(
                chosen.mention,
                opener,
                remove = { changed(MentionSyntax.remove(text, chosen)) },
                setPage = { paging = chosen },
            )
            MentionMenu(at, actions) { asked = null }
        }
        paging?.let { chosen ->
            MentionPageDialog(mentions, chosen.mention, { paging = null }) {
                changed(MentionEditing.change(text, chosen, it))
            }
        }
    }
}

private fun markOf(look: MentionLook, index: Int): String {
    val struck = if (look.broken) ";text-decoration:line-through" else ""
    val style = "color:${look.ink.css()};background-color:${look.fill.css()}$struck"
    return """<mark $MARK_INDEX="$index"><span style="$style">${escaped(look.name)}</span></mark>"""
}

private fun Color.css(): String = "#" + (toArgb() and RGB).toString(HEX).padStart(HEX_DIGITS, '0')

/** The name as plain text inside the Markdown and the HTML around it. */
private fun escaped(name: String): String = buildString {
    for (char in name) {
        when (char) {
            '&' -> append("&amp;")

            '<' -> append("&lt;")

            '>' -> append("&gt;")

            else -> {
                if (char in MARKDOWN_PUNCTUATION) append('\\')
                append(char)
            }
        }
    }
}
