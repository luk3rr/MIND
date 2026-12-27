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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.ui.controls.BarIconButton
import com.luk3rr.mind.ui.theme.LocalPalette

internal val BAR_HEIGHT = 32.dp

/** The side of the icons of the bar. */
internal val BAR_ICON = 18.dp

const val STATUS_BAR_TAG: String = "status-bar"

/**
 * The bar under a wide window: the version, whether the model provider has a key, the stopwatch while it counts, the
 * synchronization (where the app has it), the theme and the way to jump to a section.
 */
@Composable
internal fun StatusBar(
    core: CoreApi,
    workspaceId: Int,
    settings: ConfiguracoesModel,
    enabled: Boolean,
    sync: SyncBar? = null,
) {
    LaunchedEffect(settings) { if (settings.view == null) settings.load() }
    Row(
        Modifier.fillMaxWidth().background(LocalPalette.current.frame).heightIn(min = BAR_HEIGHT)
            .padding(horizontal = 14.dp).testTag(STATUS_BAR_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // What informs gives way first in a narrow window, so that the buttons at the right always fit.
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            LocalBrand.current.version?.let { BarText("v$it") }
            settings.view?.let {
                val key = if (it.keyConfigured) "OpenRouter (chave configurada)" else "não configurado"
                BarText("Provedor: $key", Modifier.weight(1f, fill = false))
            }
            TimerStrip(core, workspaceId, enabled, inBar = true)
        }
        if (sync != null) SyncIndicatorButton(sync)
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
    val next = { appearance.choose(if (dark) ThemeChoice.LIGHT else ThemeChoice.DARK) }
    BarIconButton(if (dark) "Tema escuro" else "Tema claro", "bar-theme", BAR_HEIGHT, next) {
        Icon(
            if (dark) moonIcon else sunIcon,
            contentDescription = null,
            Modifier.size(BAR_ICON),
            tint = LocalPalette.current.muted,
        )
    }
}

@Composable
internal fun BarText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        color = LocalPalette.current.muted,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun BarButton(label: String, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = BAR_HEIGHT).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) { BarText(label) }
}
