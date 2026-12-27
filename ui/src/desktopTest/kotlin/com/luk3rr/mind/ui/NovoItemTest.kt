/*
 * Filename: NovoItemTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.AuthoringApi
import com.luk3rr.mind.core.contract.AssistAction
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.CreateItemInput
import com.luk3rr.mind.core.contract.CreatedItem
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.ResolveSourceInput
import com.luk3rr.mind.core.contract.ResolvedSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SourceMatch
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Writes items down and answers the way the core does for what the form sends. */
class ScriptedAuthoring : AuthoringApi {
    val created = mutableListOf<CreateItemInput>()

    override suspend fun create(input: CreateItemInput): Result<CreatedItem> {
        val draft = input.draft
        if (draft is CardDraft && draft.front.isBlank()) {
            return fail(ErrorCode.VALIDATION_ERROR, "A frente do card não pode ficar vazia.")
        }
        created += input
        return Result.Ok(CreatedItem(100 + created.size, input.topic != null, input.source != null))
    }

    override suspend fun resolveSource(input: ResolveSourceInput): Result<ResolvedSource> = Result.Ok(
        when {
            input.text.startsWith("inteiro") -> ResolvedSource(SourceMatch.FULL, 4, input.text, "Biologia celular")
            input.text.startsWith("comeco") -> ResolvedSource(SourceMatch.PARTIAL, 4, "comeco", "Biologia celular")
            else -> ResolvedSource(SourceMatch.NONE, null, input.text, "Biologia celular")
        },
    )
}

@OptIn(ExperimentalTestApi::class)
class NovoItemTest {
    private fun androidx.compose.ui.test.ComposeUiTest.open(
        authoring: ScriptedAuthoring,
        readOnly: Boolean = false,
        assist: ScriptedAssist = ScriptedAssist(),
    ) {
        show(
            ScriptedCore(
                ScriptedStudy(cards(1)),
                readOnly = readOnly,
                library = library(),
                review = review(),
                authoring = authoring,
                assist = assist,
            ),
        )
        goTo(Section.REVISAO)
        waitForIdle()
    }

    @Test
    fun aCardIsWrittenWithATopicAndSavedApproved() = runComposeUiTest {
        val authoring = ScriptedAuthoring()
        open(authoring)
        onNodeWithTag("novo-open").performClick()
        onNodeWithTag("novo-front").performTextReplacement("O que é uma célula?")
        onNodeWithTag("novo-back").performTextReplacement("A unidade da vida.")
        onNodeWithTag("novo-topic").performTextReplacement("Citologia")
        onNodeWithTag("novo-save").performClick()
        waitForIdle()
        onNodeWithTag("novo-created").assertTextContains("Item criado e aprovado; o tópico é novo.")
        val input = authoring.created.single()
        assertEquals(
            CardDraft(com.luk3rr.mind.core.contract.CardSubtype.QA, "O que é uma célula?", "A unidade da vida."),
            input.draft,
        )
        assertEquals("Citologia", input.topic)
    }

    @Test
    fun aRefusalStaysInTheFormAndNothingIsSaved() = runComposeUiTest {
        val authoring = ScriptedAuthoring()
        open(authoring)
        onNodeWithTag("novo-open").performClick()
        onNodeWithTag("novo-save").performClick()
        waitForIdle()
        onNodeWithTag("novo-error").assertTextContains("A frente do card não pode ficar vazia.")
        assertTrue(authoring.created.isEmpty())
    }

    @Test
    fun aMultipleChoiceQuestionTakesTheOptionsAndTheAnswer() = runComposeUiTest {
        val authoring = ScriptedAuthoring()
        open(authoring)
        onNodeWithTag("novo-open").performClick()
        onNodeWithTag("novo-kind-question").performClick()
        onNodeWithTag("novo-statement").performTextReplacement("Qual organela produz energia?")
        onNodeWithTag("novo-option-A").performTextReplacement("Mitocôndria")
        onNodeWithTag("novo-why-A").performTextReplacement("Produz ATP.")
        onNodeWithTag("novo-option-B").performTextReplacement("Ribossomo")
        onNodeWithTag("novo-why-B").performTextReplacement("Faz proteínas.")
        onNodeWithTag("novo-explanation").performTextReplacement("Respiração celular.")
        onNodeWithTag("novo-save").performClick()
        waitForIdle()
        val draft = assertIs<QuestionDraft>(authoring.created.single().draft)
        assertEquals(2, draft.options.size)
        assertEquals("A", draft.answer)
    }

    @Test
    fun certoOuErradoHasNoAlternativesAndAnswersCOrE() = runComposeUiTest {
        val authoring = ScriptedAuthoring()
        open(authoring)
        onNodeWithTag("novo-open").performClick()
        onNodeWithTag("novo-kind-question").performClick()
        onNodeWithTag("novo-sub-certo_errado").performClick().assertIsSelected()
        onNodeWithTag("novo-kind-question").assertIsSelected()
        onNodeWithTag("novo-kind-card").assertIsNotSelected()
        onNodeWithTag("novo-statement").performTextReplacement("A célula é a unidade da vida.")
        onNodeWithTag("novo-answer-E").performScrollTo().performClick()
        onNodeWithTag("novo-explanation").performScrollTo().performTextReplacement("Errado.")
        onNodeWithTag("novo-save").performClick()
        waitForIdle()
        val draft = assertIs<QuestionDraft>(authoring.created.single().draft)
        assertTrue(draft.options.isEmpty())
        assertEquals("E", draft.answer)
    }

    @Test
    fun theSourceIsCheckedAgainstTheMaterialAndSavedWithTheItem() = runComposeUiTest {
        val authoring = ScriptedAuthoring()
        open(authoring)
        onNodeWithTag("novo-open").performClick()
        onNodeWithTag("novo-front").performTextReplacement("Onde nasce a energia?")
        onNodeWithTag("novo-back").performTextReplacement("Na mitocôndria.")
        onNodeWithTag("novo-material").performScrollTo().performClick()
        onNodeWithTag("novo-material-1").performClick()
        onNodeWithTag("novo-page").performScrollTo().performTextReplacement("1")
        onNodeWithTag("novo-quote").performScrollTo().performTextReplacement("comeco do texto")
        onNodeWithTag("novo-check").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("novo-match").assertTextContains("Só o começo está no material", substring = true)
        onNodeWithTag("novo-save").performClick()
        waitForIdle()
        val source = authoring.created.single().source
        assertEquals(1, source?.materialId)
        assertEquals(1, source?.page)
    }

    @Test
    fun readOnlyHidesTheWayToWriteAnItem() = runComposeUiTest {
        open(ScriptedAuthoring(), readOnly = true)
        onNodeWithTag("novo-open").assertDoesNotExist()
    }

    @Test
    fun theModelProposesAWordingAndThePersonUsesItOrThrowsItAway() = runComposeUiTest {
        val assist = ScriptedAssist(CardDraft(CardSubtype.QA, "O que é uma célula?", "A unidade básica da vida."))
        open(ScriptedAuthoring(), assist = assist)
        onNodeWithTag("novo-open").performClick()
        onNodeWithTag("novo-front").performTextReplacement("O que é celula")
        onNodeWithTag("novo-back").performTextReplacement("unidade da vida")
        onNodeWithTag("novo-assist-improve").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag(
            "novo-proposal",
        ).performScrollTo().assertTextContains("A unidade básica da vida.", substring = true)
        assertEquals(AssistAction.IMPROVE, assist.asked.single().action)
        onNodeWithTag("novo-discard").performScrollTo().performClick()
        onNodeWithTag("novo-front").assertTextContains("O que é celula", substring = true)
        onNodeWithTag("novo-assist-adjust").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("novo-use").performScrollTo().performClick()
        onNodeWithTag("novo-back").assertTextContains("A unidade básica da vida.", substring = true)
    }

    @Test
    fun whatToAdjustIsABoxOfSeveralLines() = runComposeUiTest {
        open(ScriptedAuthoring())
        onNodeWithTag("novo-open").performClick()
        onNodeWithTag("novo-instruction").performScrollTo().performTextReplacement("mais curto")
        onNodeWithTag("novo-instruction").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()

        onNodeWithTag("novo-instruction").assertTextContains("\n", substring = true)
    }

    @Test
    fun aRefusedHelpShowsWhyAndChangesNothing() = runComposeUiTest {
        val assist = ScriptedAssist(refusal = "Aceite o envio de trechos ao provedor em Configurações.")
        open(ScriptedAuthoring(), assist = assist)
        onNodeWithTag("novo-open").performClick()
        onNodeWithTag("novo-front").performTextReplacement("Pergunta")
        onNodeWithTag("novo-assist-fix").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("novo-error").performScrollTo()
            .assertTextContains("Aceite o envio de trechos ao provedor em Configurações.", substring = true)
        onNodeWithTag("novo-front").assertTextContains("Pergunta", substring = true)
    }
}
