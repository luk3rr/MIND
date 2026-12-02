/*
 * Filename: generation/SelfContained.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.text.collapseSpaces
import com.luk3rr.mind.core.workspaces.TextNormalizer

private val MARKS = Regex("[̀-ͯ]")

private const val SOURCE_NOUN = "texto|trecho|excerto|passagem|comentario|enunciado|questao|figura|grafico|tabela|" +
    "quadro|imagem|apostila|material"

private val LETTER_REFERENCE = Regex("\\b(alternativa|letra|opcao|item|afirmativa)\\s+[a-e]\\b")

private val PATTERNS = listOf(
    // "segundo o comentário", "de acordo com o texto", "com base na figura"
    Regex(
        "\\b(segundo|de acordo com|conforme|com base|baseando-se|baseado|a partir)\\s+(d?[oa]s?|n[oa]s?)?\\s*" +
            "($SOURCE_NOUN)\\b",
    ),
    // "o texto acima", "a figura apresentada", "o trecho a seguir"
    Regex(
        "\\b($SOURCE_NOUN)\\s+(acima|abaixo|anterior|a seguir|apresentad[oa]s?|citad[oa]s?|fornecid[oa]s?|" +
            "mencionad[oa]s?|dad[oa]s?)\\b",
    ),
    // "nesta questão", "da questão", "a questão"
    Regex("\\b(n?[ao]|d[ao]|nest[ae]|dest[ae]|ness[ae]|dess[ae])\\s+questao\\b"),
    // "no comentário", "do enunciado", "na figura"
    Regex("\\b(n?[oa]|d[oa])\\s+(comentario|enunciado|figura|grafico|tabela|quadro|imagem)\\b"),
)

/** The text without accents. */
internal fun withoutAccents(text: String, normalizer: TextNormalizer): String = normalizer.nfd(text).replace(MARKS, "")

/**
 * Whether a card front or a question statement leans on the material it was made from ("segundo o comentário", "o texto
 * acima"). A letter of an alternative counts only for cards ([letters]), which have no alternatives of their own.
 */
internal fun dependsOnSource(text: String, normalizer: TextNormalizer, letters: Boolean = false): Boolean {
    val flat = collapseSpaces(withoutAccents(text, normalizer).lowercase())
    return PATTERNS.any { it.containsMatchIn(flat) } || (letters && LETTER_REFERENCE.containsMatchIn(flat))
}
