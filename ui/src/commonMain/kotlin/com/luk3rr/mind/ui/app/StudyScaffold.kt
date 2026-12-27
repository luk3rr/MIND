/*
 * Filename: StudyScaffold.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.OutlinedButton
import kotlin.math.roundToInt

/** A window narrower or shorter than this has the study controls folded until the person says otherwise. */
private val SMALL_WINDOW = 600.dp

/** With less height than this for the screen, fixed actions would leave nothing to read above them. */
private val PINNING_HEIGHT = 240.dp

private val GAP = 16.dp

/** Whether the filters and settings of the study screens are shown, and how to show or hide them. */
internal class StudyControls(val open: Boolean, val toggle: () -> Unit)

/** The choice of this device; before there is one, the size of the window decides. */
@Composable
internal fun rememberStudyControls(): StudyControls {
    val appearance = LocalAppearance.current
    var local: Boolean? by remember { mutableStateOf(null) }
    val window = LocalWindowInfo.current.containerSize
    val side = with(LocalDensity.current) { minOf(window.width, window.height).toDp() }
    val small = side < SMALL_WINDOW
    val open = appearance?.studyControls ?: local ?: !small
    return StudyControls(open) {
        local = !open
        appearance?.showStudyControls(!open)
    }
}

@Composable
internal fun StudyControlsToggle(controls: StudyControls) {
    OutlinedButton(controls.toggle, Modifier.testTag("study-controls")) {
        Text(if (controls.open) "Filtros ▴" else "Filtros ▾")
    }
}

/**
 * The part of a study screen that another question or card takes: when the next one arrives and is not all in sight,
 * the screen scrolls to its start. [shown] identifies what is there; `null` while there is nothing yet.
 */
@Composable
internal fun StudyItem(scroll: ScrollState, shown: Any?, content: @Composable () -> Unit) {
    var top by remember { mutableStateOf(0) }
    var height by remember { mutableStateOf(0) }
    var last by remember { mutableStateOf(shown) }
    LaunchedEffect(shown) {
        if (shown == null || shown == last) return@LaunchedEffect
        val first = last == null
        last = shown
        if (first) return@LaunchedEffect
        // Two frames: one composes what arrived, the other measures it.
        withFrameNanos {}
        withFrameNanos {}
        val inSight = top >= scroll.value && top + height <= scroll.value + scroll.viewportSize
        if (!inSight) scroll.scrollTo(top)
    }
    Box(
        Modifier.fillMaxWidth().onGloballyPositioned {
            top = it.positionInParent().y.roundToInt()
            height = it.size.height
        },
    ) { content() }
}

/**
 * A study screen: what scrolls and, under it, the actions that answer what is shown. They follow the content while it
 * fits and stay at the bottom of the screen when it does not, so they are never below the fold.
 */
@Composable
internal fun StudyScaffold(
    scroll: ScrollState,
    modifier: Modifier,
    actions: (@Composable ColumnScope.() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier) {
        val pinned = maxHeight >= PINNING_HEIGHT
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(GAP)) {
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(GAP),
            ) {
                content()
                if (!pinned) actions?.invoke(this)
            }
            if (pinned) actions?.invoke(this)
        }
    }
}
