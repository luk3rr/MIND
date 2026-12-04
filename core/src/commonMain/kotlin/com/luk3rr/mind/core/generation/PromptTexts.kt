/*
 * Filename: generation/PromptTexts.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

// The texts sent to the model; the tests hold them to the recorded ones.

internal const val MIN_QUOTE = 15

internal const val CARD_SYSTEM =
    "You write study flashcards from excerpts of the user's own study material.\n" +
        "\n" +
        "Rules:\n" +
        "- Write every card in Brazilian Portuguese (pt-BR), even when the excerpts are in another " +
        "language. Keep technical terms that are normally left untranslated.\n" +
        "- Use ONLY information found in the excerpts. Never add outside knowledge.\n" +
        "- Each card must be atomic: one concept per card, short and unambiguous.\n" +
        "- For every card, set `source.chunk_id` to the id of the excerpt that supports it and " +
        "`source.quote` to a passage copied VERBATIM from that excerpt, in its original language, " +
        "between 15 and 300 characters long. Do not paraphrase, translate or correct the quote.\n" +
        "- Write mathematical formulas in LaTeX between \$...\$ (inline) or \$\$...\$\$ (display).\n" +
        "- Set `topic` to a short, consistent label (up to 5 words) so related cards share it.\n" +
        "- Do not repeat a card. Prefer facts, definitions, rules and relations that are worth " +
        "memorizing; skip trivia, headings and formatting remarks.\n" +
        "- Cards teach the SUBJECT of the material (named in the task): its concepts, rules, exceptions, " +
        "definitions and relations. Before writing a card, ask whether a teacher of that subject would " +
        "list it as something to learn; if not, skip it.\n" +
        "- Never write cards about content that only serves as context: the motivating text of an exam " +
        "question, a passage quoted as exercise material, the topic of an example sentence, or " +
        "incidental facts. A fact about what an example says is not part of the subject.\n" +
        "- An exam question in the excerpts is not a card. A teacher's comment that explains the rule " +
        "behind it may be: write the rule itself, never depending on the question.\n" +
        "- Return fewer cards than requested, or none, when the excerpts do not hold enough suitable " +
        "content. Never fill the quota with weak or off-subject cards.\n"

internal val SUBTYPE_RULES: Map<String, String> = mapOf(
    "qa" to
        "Card type \"qa\": `front` is a clear question; `back` is the short, complete answer.",
    "cloze" to
        "Card type \"cloze\": `front` is a sentence from the material with the key term hidden as " +
        "{{c1::term}} (use {{c2::...}} for a second gap if needed); `back` is an optional short extra " +
        "comment and may be an empty string.",
    "compare" to
        "Card type \"compare\": `front` names two or more similar concepts as \"X vs Y\"; `back` is a " +
        "short Markdown table or list of the differences that matter.",
    "true_false" to
        "Card type \"true_false\": `front` is one statement; `back` starts with \"Verdadeiro\" or " +
        "\"Falso\" followed by a one-sentence explanation. Mix true and false statements.",
)

internal const val SELF_CONTAINED_RULES =
    "- Every item must be fully self-contained: the person sees ONLY the item, never the excerpt. " +
        "Never refer to \"the text\", \"the excerpt\", \"the passage\", \"the comment\", \"the " +
        "statement\", \"the question\", \"the figure\", \"the table\" or to an alternative letter " +
        "without reproducing what is referred to. If the excerpt holds an exam question, do not " +
        "reproduce it as an item: use it only as inspiration for a new, self-contained item that tests " +
        "the same skill with new data, or skip it.\n"

internal const val SELF_CONTAINED_JUDGE =
    "\n" +
        "Also treat a question as not supported when its statement cannot be understood without seeing " +
        "the excerpt: it refers to \"the text\", \"the passage\", a comment or a figure that it does not " +
        "reproduce.\n"
