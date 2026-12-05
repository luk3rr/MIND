/*
 * Filename: PlanChrome.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** The title of a screen of the planning, with its actions beside it. */
@Composable
internal fun PlanTitle(title: String, actions: @Composable FlowRowScope.() -> Unit = {}) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f).testTag(SCREEN_TITLE_TAG), style = MaterialTheme.typography.headlineMedium)
        actions()
    }
}

/** What a screen shows while the planning is being read, or when it could not be. */
@Composable
internal fun PlanNotReady(model: PlanningModel, recover: @Composable () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    when (val state = model.state) {
        PlanningState.Loading -> Text("Carregando…", color = MaterialTheme.colorScheme.onSurfaceVariant)

        is PlanningState.Failed -> PlanNotice(
            "Não foi possível abrir o planejamento",
            "${state.message} Nada foi alterado.",
            "plan-failed",
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Button({ scope.launch { model.retry() } }, Modifier.testTag("plan-retry")) { Text("Tentar de novo") }
                recover()
            }
        }

        is PlanningState.Ready -> Unit
    }
}

/** A panel that says what the screen has instead of its content, and what can be done about it. */
@Composable
internal fun PlanNotice(title: String, text: String, tag: String, action: @Composable () -> Unit = {}) {
    Card(Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            action()
        }
    }
}
