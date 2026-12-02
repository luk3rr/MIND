/*
 * Filename: generation/Profile.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

/** What a question of a profile has to look like. */
internal class Profile(val subtype: String, val options: Int, val calculation: Boolean = false)

internal val PROFILES: Map<String, Profile> = mapOf(
    "certo_errado" to Profile("certo_errado", 2),
    "multiple_choice_4" to Profile("multiple_choice", 4),
    "multiple_choice_5" to Profile("multiple_choice", 5),
    "calculation_4" to Profile("multiple_choice", 4, calculation = true),
    "calculation_5" to Profile("multiple_choice", 5, calculation = true),
)
