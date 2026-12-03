/*
 * Filename: Appearance.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

private val TOUCH_TARGET = 48.dp

/** The theme the person wants; dark is what the app starts with. */
enum class ThemeChoice(val label: String) {
    DARK("Escuro"),
    LIGHT("Claro"),
    SYSTEM("Como o sistema"),
}

/** How the app looks on this device, kept in [memory] where there is one. */
class Appearance(private val memory: SessionMemory?) {
    var theme by mutableStateOf(memory?.theme() ?: ThemeChoice.DARK)
        private set

    fun choose(next: ThemeChoice) {
        theme = next
        memory?.saveTheme(next)
    }

    /** Whether the screens are drawn dark. */
    @Composable
    fun dark(): Boolean = when (theme) {
        ThemeChoice.DARK -> true
        ThemeChoice.LIGHT -> false
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
    }
}

/** The appearance of the app; `null` outside it (previews and tests of one screen). */
val LocalAppearance = staticCompositionLocalOf<Appearance?> { null }

/** The choice of the theme, in the settings. */
@Composable
internal fun AppearanceCard() {
    val appearance = LocalAppearance.current ?: return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Aparência", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeChoice.entries.forEach { choice ->
                    FilterChip(
                        appearance.theme == choice,
                        { appearance.choose(choice) },
                        { Text(choice.label) },
                        Modifier.heightIn(min = TOUCH_TARGET).testTag("theme-${choice.name}"),
                    )
                }
            }
        }
    }
}
