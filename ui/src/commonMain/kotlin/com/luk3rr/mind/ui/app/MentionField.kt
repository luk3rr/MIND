/*
 * Filename: MentionField.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import com.luk3rr.mind.core.mentions.EditedText
import com.luk3rr.mind.core.mentions.FoundMention
import com.luk3rr.mind.core.mentions.Mention
import com.luk3rr.mind.core.mentions.MentionEditing
import com.luk3rr.mind.core.mentions.MentionKind
import com.luk3rr.mind.core.mentions.MentionQuery
import com.luk3rr.mind.core.mentions.MentionSyntax
import com.luk3rr.mind.core.mentions.MentionTarget
import com.luk3rr.mind.core.mentions.PagedQuery
import com.luk3rr.mind.ui.controls.OutlinedTextArea
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Palette
import kotlinx.coroutines.launch

/** A stretch of the text shown as something shorter: where it is in the text and where on the screen. */
private class Chip(val found: FoundMention, val shownStart: Int, val shownEnd: Int)

/** The text on the screen, each mention as its `@Name`, and how positions go from one to the other. */
private class Shown(val text: AnnotatedString, val chips: List<Chip>) : OffsetMapping {
    override fun originalToTransformed(offset: Int): Int {
        val chip = chips.lastOrNull { it.found.start < offset } ?: return offset
        return if (offset < chip.found.end) chip.shownEnd else offset - chip.found.end + chip.shownEnd
    }

    override fun transformedToOriginal(offset: Int): Int {
        val chip = chips.lastOrNull { it.shownStart < offset } ?: return offset
        if (offset >= chip.shownEnd) return offset - chip.shownEnd + chip.found.end
        val nearStart = offset - chip.shownStart < chip.shownEnd - offset
        return if (nearStart) chip.found.start else chip.found.end
    }
}

private fun shown(text: String, mentions: MentionsModel, palette: Palette): Shown {
    val chips = mutableListOf<Chip>()
    val builder = AnnotatedString.Builder()
    var from = 0
    MentionSyntax.find(text).forEach { found ->
        builder.append(text.substring(from, found.start))
        val look = mentions.look(found.mention, palette)
        val struck = if (look.broken) TextDecoration.LineThrough else null
        val start = builder.length
        builder.pushStyle(SpanStyle(color = look.ink, background = look.fill, textDecoration = struck))
        builder.append(look.name)
        builder.pop()
        chips += Chip(found, start, builder.length)
        from = found.end
    }
    builder.append(text.substring(from))
    return Shown(builder.toAnnotatedString(), chips)
}

/** What is being typed in a description: the text with its cursor, and the list an `@` opens. */
private class MentionTyping(private val editor: TaskEditor) {
    var value by mutableStateOf(TextFieldValue(editor.description))
        private set
    var focused by mutableStateOf(false)

    /** The `@` whose list was closed with Esc. */
    private var dismissed by mutableStateOf<Int?>(null)

    /** The line of the list the keys are on. */
    var chosen by mutableIntStateOf(0)

    val query: MentionQuery?
        get() = value.selection.takeIf { it.collapsed && focused }
            ?.let { MentionEditing.query(value.text, it.start) }
            ?.takeIf { it.at != dismissed }

    /** The text may be changed from outside the field, as when a mention is removed by its menu. */
    fun follow() {
        if (value.text != editor.description) value = TextFieldValue(editor.description, TextRange(value.selection.end))
    }

    fun write(text: String, cursor: Int) {
        value = TextFieldValue(text, TextRange(cursor))
        editor.description = text
    }

    fun type(typed: TextFieldValue) {
        val edited = MentionEditing.edit(
            EditedText(value.text, value.selection.start, value.selection.end),
            EditedText(typed.text, typed.selection.start, typed.selection.end),
        )
        value = typed.copy(
            text = edited.text,
            selection = TextRange(edited.start, edited.end),
            composition = typed.composition.takeIf { edited.text == typed.text },
        )
        editor.description = edited.text
        if (query == null) dismissed = null
    }

    fun insert(asked: MentionQuery, mention: Mention) {
        // More may have been typed while it was being linked.
        val now = MentionEditing.query(value.text, value.selection.start)?.takeIf { it.at == asked.at } ?: asked
        val done = MentionEditing.insert(value.text, now, mention)
        write(done.text, done.start)
    }

    /** The keys of the open list; `false` leaves the key to the field. */
    fun onKey(event: KeyEvent, found: List<MentionTarget>, pick: (MentionTarget) -> Unit): Boolean {
        val asked = query ?: return false
        val does = keyAction(event.key, asked, found, pick) ?: return false
        if (event.type == KeyEventType.KeyDown) does()
        // Released too, or the key reaches the dialog under the list.
        return true
    }

    private fun keyAction(
        key: Key,
        asked: MentionQuery,
        found: List<MentionTarget>,
        pick: (MentionTarget) -> Unit,
    ): (() -> Unit)? = when (key) {
        Key.Escape -> ({ dismissed = asked.at })
        Key.DirectionDown -> ({ move(1, found.size) })
        Key.DirectionUp -> ({ move(-1, found.size) })
        Key.Enter, Key.NumPadEnter, Key.Tab -> found.getOrNull(chosen.coerceAtLeast(0))?.let { { pick(it) } }
        else -> null
    }

    private fun move(step: Int, size: Int) {
        if (size > 0) chosen = (chosen + step).mod(size)
    }
}

/**
 * The description being typed: an `@` opens the list of what can be mentioned, filtered by what follows it, and each
 * mention is one block that shows the name of what it points to.
 */
@Composable
internal fun MentionField(
    model: PlanningModel,
    editor: TaskEditor,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    tall: Boolean = false,
) {
    val mentions = model.mentions
    val scope = rememberCoroutineScope()
    val typing = remember(editor) { MentionTyping(editor) }
    typing.follow()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var menu by remember { mutableStateOf<Pair<FoundMention, Offset>?>(null) }
    var paging by remember { mutableStateOf<FoundMention?>(null) }
    val display = shown(typing.value.text, mentions, LocalPalette.current)
    val query = typing.query
    val asked = query?.let { MentionEditing.paged(it.text) }
    val found = asked?.let { listed(model, editor, it) }.orEmpty()
    val open = query != null && (found.isNotEmpty() || !query.text.endsWith(' '))
    LaunchedEffect(query?.at) { if (query != null) mentions.refresh() }
    LaunchedEffect(query) { typing.chosen = 0 }

    fun pick(target: MentionTarget) {
        val at = typing.query ?: return
        val page = pageOf(MentionEditing.paged(at.text), target)
        scope.launch { mentions.link(target)?.let { typing.insert(at, it.copy(page = page)) } }
    }

    OutlinedTextArea(
        typing.value,
        typing::type,
        modifier.onPreviewKeyEvent { open && typing.onKey(it, found, ::pick) }
            .onFocusChanged { typing.focused = it.hasFocus },
        visualTransformation = VisualTransformation { TransformedText(display.text, display) },
        onTextLayout = { layout = it },
        minLines = minLines,
        tall = tall,
        textModifier = Modifier.onChipTap(display, { layout }) { chip, at -> menu = chip to at },
    ) {
        val result = layout
        if (open && result != null) {
            val cursor = display.originalToTransformed(typing.value.selection.start)
                .coerceAtMost(result.layoutInput.text.length)
            MentionList(result.getCursorRect(cursor), found, typing.chosen, { pageOf(asked, it) }, ::pick)
        }
        menu?.let { (chip, at) -> FieldMenu(mentions, typing, chip, at, { paging = chip }) { menu = null } }
        paging?.let { chip ->
            MentionPageDialog(mentions, chip.mention, { paging = null }) {
                val text = MentionEditing.change(typing.value.text, chip, it)
                typing.write(text, chip.start + MentionSyntax.markdown(it).length)
            }
        }
    }
}

@Composable
private fun FieldMenu(
    mentions: MentionsModel,
    typing: MentionTyping,
    asked: FoundMention,
    at: Offset,
    setPage: () -> Unit,
    close: () -> Unit,
) {
    val remove = {
        val text = MentionSyntax.remove(typing.value.text, asked)
        typing.write(text, asked.start.coerceAtMost(text.length))
    }
    val actions = mentions.actionsOf(asked.mention, LocalMentionOpener.current, remove, setPage)
    MentionMenu(at, actions, close)
}

/** A click or a touch on a mention, which still puts the cursor where the field wants it. */
private fun Modifier.onChipTap(
    display: Shown,
    layout: () -> TextLayoutResult?,
    tapped: (FoundMention, Offset) -> Unit,
): Modifier = pointerInput(display.text) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val at = waitForUpOrCancellation(PointerEventPass.Initial)?.position ?: return@awaitEachGesture
        display.chips.firstOrNull { chip -> layout()?.covers(chip, at) == true }?.let { tapped(it.found, at) }
    }
}

/** What is listed for what was typed; the card being written is not listed to itself. */
private fun listed(model: PlanningModel, editor: TaskEditor, query: PagedQuery): List<MentionTarget> {
    val preferred = model.plan?.subject(editor.subjectUid)?.workspace?.id
    return model.mentions.index?.search(query.name, preferred).orEmpty()
        .filterNot { it.kind == MentionKind.CARD && it.uid == editor.taskUid }
}

/** The page a target gets from what was typed: none when the digits are part of its name. */
private fun pageOf(typed: PagedQuery?, target: MentionTarget): Int? {
    val asked = typed?.page ?: return null
    val whole = "${typed.name}:$asked".replace(" ", "")
    return target.pageFor(asked).takeUnless { target.name.replace(" ", "").contains(whole, ignoreCase = true) }
}

private fun TextLayoutResult.covers(chip: Chip, at: Offset): Boolean =
    (chip.shownStart until minOf(chip.shownEnd, layoutInput.text.length)).any { getBoundingBox(it).contains(at) }
