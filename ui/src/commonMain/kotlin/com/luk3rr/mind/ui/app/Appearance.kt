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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.TOUCH_TARGET

/** The theme the person wants; dark is what the app starts with. */
enum class ThemeChoice(val label: String) {
    DARK("Escuro"),
    LIGHT("Claro"),
    SYSTEM("Como o sistema"),
}

private const val COMPACT_SCALE = 0.92f
private const val LARGE_SCALE = 1.15f

/** How large the letters are, over the sizes of the style guide. */
enum class TextSize(val label: String, val scale: Float) {
    COMPACT("Compacto", COMPACT_SCALE),
    NORMAL("Normal", 1f),
    LARGE("Grande", LARGE_SCALE),
}

private const val THEME = "theme"
private const val TEXT_SIZE = "text-size"
private const val MENU = "menu"
private const val COLLAPSED = "collapsed"
private const val CARD_ANIMATION = "card-animation"
private const val OFF = "off"

/** How the app looks on this device, kept in [memory] where there is one. */
class Appearance(private val memory: SessionMemory?) {
    var theme by mutableStateOf(saved(THEME, ThemeChoice.DARK))
        private set
    var textSize by mutableStateOf(saved(TEXT_SIZE, TextSize.NORMAL))
        private set

    /** Whether the side menu shows only the icons. */
    var menuCollapsed by mutableStateOf(memory?.preference(MENU) == COLLAPSED)
        private set

    /** Whether the card of the Study screen turns over and the next one slides in. */
    var cardAnimations by mutableStateOf(memory?.preference(CARD_ANIMATION) != OFF)
        private set

    fun animateCards(animate: Boolean) {
        cardAnimations = animate
        memory?.savePreference(CARD_ANIMATION, if (animate) null else OFF)
    }

    fun choose(next: ThemeChoice) {
        theme = next
        memory?.savePreference(THEME, next.name)
    }

    fun choose(next: TextSize) {
        textSize = next
        memory?.savePreference(TEXT_SIZE, next.name)
    }

    fun toggleMenu() {
        menuCollapsed = !menuCollapsed
        memory?.savePreference(MENU, if (menuCollapsed) COLLAPSED else null)
    }

    private inline fun <reified T : Enum<T>> saved(key: String, otherwise: T): T {
        val name = memory?.preference(key)
        return enumValues<T>().firstOrNull { it.name == name } ?: otherwise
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
            Text("Tamanho do texto", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextSize.entries.forEach { size ->
                    FilterChip(
                        appearance.textSize == size,
                        { appearance.choose(size) },
                        { Text(size.label) },
                        Modifier.heightIn(min = TOUCH_TARGET).testTag("text-size-${size.name}"),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Animações do card", style = MaterialTheme.typography.titleSmall)
                Switch(
                    appearance.cardAnimations,
                    { appearance.animateCards(it) },
                    Modifier.testTag("card-animations"),
                )
            }
        }
    }
}
