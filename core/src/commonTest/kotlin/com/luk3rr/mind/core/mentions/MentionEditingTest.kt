/*
 * Filename: mentions/MentionEditingTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mentions

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val MENTION = Mention(MentionRef(MentionKind.CARD, "c1"), "Crase")
private val LINK = MentionSyntax.markdown(MENTION)
private val TEXT = "a $LINK b"
private val END = 2 + LINK.length

class MentionEditingTest {
    private fun edit(old: EditedText, new: EditedText) = MentionEditing.edit(old, new)

    @Test
    fun theCursorJumpsOverAMention() {
        assertEquals(END, edit(EditedText(TEXT, 2), EditedText(TEXT, 3)).start)
        assertEquals(2, edit(EditedText(TEXT, END), EditedText(TEXT, END - 1)).start)
    }

    @Test
    fun deletingOneCharacterOfAMentionDeletesItWhole() {
        val backspace = edit(EditedText(TEXT, END), EditedText(TEXT.removeRange(END - 1, END), END - 1))
        assertEquals(EditedText("a  b", 2), backspace)
        val forward = edit(EditedText(TEXT, 2), EditedText(TEXT.removeRange(2, 3), 2))
        assertEquals(EditedText("a  b", 2), forward)
    }

    @Test
    fun whatIsTypedAroundOrInsideAMentionLeavesItWhole() {
        val before = EditedText("a x$LINK b", 3)
        assertEquals(before, edit(EditedText(TEXT, 2), before))
        val inside = TEXT.substring(0, 5) + "x" + TEXT.substring(5)
        assertEquals(EditedText("a ${LINK}x b", END + 1), edit(EditedText(TEXT, 5), EditedText(inside, 6)))
    }

    @Test
    fun aSelectionOverTheWholeMentionIsDeletedAsAsked() {
        val asked = EditedText("a  b", 2)
        assertEquals(asked, edit(EditedText(TEXT, 2, END), asked))
    }

    @Test
    fun theListOpensAfterAnAtThatStartsAWord() {
        assertEquals(MentionQuery(0, ""), MentionEditing.query("@", 1))
        assertEquals(MentionQuery(4, "guia de c"), MentionEditing.query("ler @guia de c", 14))
        assertNull(MentionEditing.query("a@b", 3))
        assertNull(MentionEditing.query("@ a", 3))
        assertNull(MentionEditing.query("@a\nb", 4))
        assertNull(MentionEditing.query(TEXT, END))
    }

    @Test
    fun choosingPutsTheMentionWhereTheAtWas() {
        val done = MentionEditing.insert("ler @cra hoje", MentionQuery(4, "cra"), MENTION)
        assertEquals("ler $LINK hoje", done.text)
        assertEquals(4 + LINK.length + 1, done.start)
    }
}
