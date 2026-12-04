package com.deniz0706.ykstakip.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Timing rules for the clay motion language (pure, unit-tested). */
internal object ClayMotion {
    const val STAGGER_MS = 55L
    const val MAX_STAGGER_STEPS = 8

    fun staggerDelayMs(index: Int): Long = index.coerceIn(0, MAX_STAGGER_STEPS) * STAGGER_MS
}

/**
 * Squishy press: the element gets wide and flat while the finger is down and
 * wobbles back like jelly on release. Apply it BEFORE clayRaised/clayInset so the
 * whole drawn surface (shadow included) squashes with it.
 */
@Composable
fun Modifier.squishy(
    onClick: () -> Unit,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = Role.Button,
    pressedScaleX: Float = 1.04f,
    pressedScaleY: Float = 0.92f
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val down = pressed && enabled
    val scaleXValue by animateFloatAsState(
        targetValue = if (down) pressedScaleX else 1f,
        animationSpec = spring(dampingRatio = 0.32f, stiffness = 420f),
        label = "squish-x"
    )
    val scaleYValue by animateFloatAsState(
        targetValue = if (down) pressedScaleY else 1f,
        animationSpec = spring(dampingRatio = 0.32f, stiffness = 420f),
        label = "squish-y"
    )
    return this
        .graphicsLayer {
            scaleX = scaleXValue
            scaleY = scaleYValue
            transformOrigin = TransformOrigin(0.5f, 0.9f)
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onClick = onClick
        )
}

/** Pop-in: scales up with a soft overshoot, fades in and rises. [index] staggers siblings. */
@Composable
fun Modifier.clayEnter(index: Int = 0): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(ClayMotion.staggerDelayMs(index))
        progress.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f))
    }
    return this.graphicsLayer {
        val p = progress.value
        val s = 0.82f + 0.18f * p
        scaleX = s
        scaleY = s
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 36.dp.toPx()
    }
}

/** Slow breathing float for hero elements. Use sparingly: it runs forever. */
@Composable
fun Modifier.clayFloat(amplitudeDp: Float = 3f, periodMs: Int = 3200): Modifier {
    val transition = rememberInfiniteTransition(label = "clay-float")
    val offset by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(periodMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "clay-float-y"
    )
    return this.graphicsLayer { translationY = offset * amplitudeDp.dp.toPx() }
}
