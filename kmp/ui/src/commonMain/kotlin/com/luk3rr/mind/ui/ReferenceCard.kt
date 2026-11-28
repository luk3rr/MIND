/*
 * Filename: ReferenceCard.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

/** A card of the rendering gallery: a title and the Markdown (with LaTeX) of its text. */
data class ReferenceCard(val title: String, val markdown: String)

/**
 * Invented cards that cover what the study cards need: text styles, lists, code, tables, and math in
 * line and in block. They stand for the content the Electron app renders with KaTeX.
 */
val REFERENCE_CARDS: List<ReferenceCard> =
    listOf(
        ReferenceCard(
            "Text styles",
            "**Photosynthesis** turns *light* into ~~heat~~ chemical energy. Water is H~2~O and " +
                "the area is 10 m^2^. A `code span`, and a [link](https://example.com).",
        ),
        ReferenceCard(
            "Lists",
            "1. Glycolysis\n2. Krebs cycle\n   - produces NADH\n   - produces FADH2\n3. Oxidative phosphorylation\n\n" +
                "- [x] done\n- [ ] to review",
        ),
        ReferenceCard(
            "Code",
            "```kotlin\nfun fibonacci(n: Int): Int =\n" +
                "    if (n < 2) n else fibonacci(n - 1) + fibonacci(n - 2)\n```\n\n" +
                "```python\nsquares = [x ** 2 for x in range(10)]\n```",
        ),
        ReferenceCard(
            "Table",
            "| Stage | Place | Output |\n|---|---|---|\n| Glycolysis | Cytoplasm | 2 ATP |\n" +
                "| Krebs cycle | Matrix | 2 ATP |\n| Chain | Membrane | 28 ATP |",
        ),
        ReferenceCard(
            "Inline math",
            "The net reaction is \$6CO_2 + 6H_2O \\to C_6H_{12}O_6 + 6O_2\$ and the energy is " +
                "\$E = mc^2\$, with \$\\alpha, \\beta, \\gamma\$ and \$x_{i}^{2}\$.",
        ),
        ReferenceCard(
            "Block math: fraction and root",
            "The roots of a quadratic equation:\n\n\$\$x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}\$\$",
        ),
        ReferenceCard(
            "Block math: sum, integral, limit",
            "\$\$\\sum_{k=1}^{n} k = \\frac{n(n+1)}{2} \\qquad " +
                "\\int_0^{\\infty} e^{-x^2}\\,dx = \\frac{\\sqrt{\\pi}}{2} \\qquad " +
                "\\lim_{x \\to 0} \\frac{\\sin x}{x} = 1\$\$",
        ),
        ReferenceCard(
            "Block math: matrix and cases",
            "\$\$A = \\begin{pmatrix} 1 & 2 \\\\ 3 & 4 \\end{pmatrix}, \\quad " +
                "|x| = \\begin{cases} x & x \\ge 0 \\\\ -x & x < 0 \\end{cases}\$\$",
        ),
        ReferenceCard(
            "Math next to text",
            "A **sentence** with a formula \$\\bar{x} = \\frac{1}{n}\\sum_{i=1}^{n} x_i\$ in the middle, " +
                "then a list:\n\n- the mean \$\\mu\$\n- the variance \$\\sigma^2\$",
        ),
    )
