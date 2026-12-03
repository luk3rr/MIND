/*
 * Filename: StatusBar.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.ui.theme.LocalFrameColors

internal val BAR_HEIGHT = 32.dp

const val STATUS_BAR_TAG: String = "status-bar"

/**
 * The bar under a wide window: the version, whether the model provider has a key, the stopwatch while it counts, the
 * theme and the way to jump to a section.
 */
@Composable
internal fun StatusBar(core: CoreApi, workspaceId: Int, settings: ConfiguracoesModel, enabled: Boolean) {
    LaunchedEffect(settings) { if (settings.view == null) settings.load() }
    Row(
        Modifier.fillMaxWidth().background(LocalFrameColors.current.bar).heightIn(min = BAR_HEIGHT)
            .padding(horizontal = 14.dp).testTag(STATUS_BAR_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        LocalBrand.current.version?.let { BarText("v$it") }
        settings.view?.let {
            BarText(if (it.keyConfigured) "Provedor: OpenRouter (chave configurada)" else "Provedor: não configurado")
        }
        TimerStrip(core, workspaceId, enabled, inBar = true)
        Spacer(Modifier.weight(1f))
        ThemeButton()
        val switch = LocalQuickSwitch.current
        if (switch != null) BarButton("Ir para… (Ctrl+S)", "bar-switch") { switch.show() }
    }
}

/** Goes from the dark theme to the light one and back, starting from what is on the screen. */
@Composable
private fun ThemeButton() {
    val appearance = LocalAppearance.current ?: return
    val dark = appearance.dark()
    BarButton(if (dark) "☾ Tema escuro" else "☀ Tema claro", "bar-theme") {
        appearance.choose(if (dark) ThemeChoice.LIGHT else ThemeChoice.DARK)
    }
}

@Composable
internal fun BarText(text: String) {
    Text(text, color = LocalFrameColors.current.barInk, style = MaterialTheme.typography.bodySmall, maxLines = 1)
}

@Composable
internal fun BarButton(label: String, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = BAR_HEIGHT).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) { BarText(label) }
}
