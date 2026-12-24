/*
 * Filename: CardFlip.kt
 * Created on: December 23, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Card

private const val TURN_MS = 350
private const val SLIDE_MS = 200
private const val HALF_TURN = 180f
private const val EDGE_ON = 90f
private val SLIDE_FROM = 40.dp

/** How far the eye is from the card: near enough to see it turn, far enough not to swell a wide one. */
private val CAMERA_DEPTH = 2000.dp

/** Both Android and Skia count the distance of the camera in units of 72 pixels. */
private const val PIXELS_PER_CAMERA_UNIT = 72f

/** Slides in, from the side, every card that takes the place of another one while the screen is open. */
@Composable
internal fun SlidingIn(turn: Int, animated: Boolean, content: @Composable () -> Unit) {
    var seen: Int? by remember { mutableStateOf(null) }
    key(turn) {
        val progress = remember { Animatable(if (animated && seen != null) 0f else 1f) }
        LaunchedEffect(Unit) {
            seen = turn
            progress.animateTo(1f, tween(SLIDE_MS))
        }
        Box(
            Modifier.graphicsLayer {
                translationX = (1f - progress.value) * SLIDE_FROM.toPx()
                alpha = progress.value
            },
        ) { content() }
    }
}

/**
 * A card with two sides that turns over, like a page, when [revealed]. The side away from the person is drawn turned
 * back by half a turn, so its text is never mirrored. Only the look waits for the turn: the answer is already given.
 */
@Composable
internal fun FlippingCard(
    revealed: Boolean,
    animated: Boolean,
    front: @Composable () -> Unit,
    back: @Composable () -> Unit,
) {
    val target = if (revealed) HALF_TURN else 0f
    val angle = remember { Animatable(target) }
    LaunchedEffect(revealed, animated) {
        // Going back to the question (the card was edited) is not a turn of the person.
        if (revealed && animated) {
            angle.animateTo(target, tween(TURN_MS, easing = FastOutSlowInEasing))
        } else {
            angle.snapTo(target)
        }
    }
    val showBack by remember(animated, revealed) {
        derivedStateOf { if (animated) angle.value >= EDGE_ON && revealed else revealed }
    }
    Card(
        Modifier.fillMaxWidth().testTag("study-card").graphicsLayer {
            val turned = if (animated && revealed) angle.value else 0f
            rotationY = if (turned < EDGE_ON) turned else turned - HALF_TURN
            cameraDistance = CAMERA_DEPTH.toPx() / PIXELS_PER_CAMERA_UNIT
        },
    ) {
        val growing = if (animated) Modifier.animateContentSize(tween(TURN_MS / 2)) else Modifier
        Column(
            growing.fillMaxWidth().testTag(if (showBack) "card-back" else "card-front").padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showBack) back() else front()
        }
    }
}
