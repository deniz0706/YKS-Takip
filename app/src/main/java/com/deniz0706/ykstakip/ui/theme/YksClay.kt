package com.deniz0706.ykstakip.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal data class ClayTones(val top: Color, val shadow: Color)

internal fun clayTones(base: Color, dark: Boolean): ClayTones = ClayTones(
    top = lerp(base, Color.White, if (dark) 0.035f else 0.26f),
    shadow = Color.Black.copy(alpha = if (dark) 0.28f else 0.085f)
)

@Composable
fun Modifier.clayRaised(shape: Shape = RoundedCornerShape(YksTokens.Shape.panel), depth: Dp = 10.dp, tint: Color? = null): Modifier {
    val colors = MaterialTheme.colorScheme
    val tones = clayTones(tint ?: colors.surfaceContainerLow, colors.background.luminance() < 0.5f)
    // Matte, inflated clay: shallow tonal roll-off and a broad contact shadow.
    // Deliberately avoids glass rims, sharp specular streaks and high-contrast gradients.
    val base = tint ?: colors.surfaceContainerLow
    val dark = colors.background.luminance() < 0.5f
    val softShadow = tones.shadow.copy(alpha = tones.shadow.alpha * 0.58f)
    val domeTop = lerp(base, Color.White, if (dark) 0.018f else 0.075f)
    val domeMid = lerp(base, Color.White, if (dark) 0.008f else 0.025f)
    val domeBottom = lerp(base, Color.Black, if (dark) 0.045f else 0.035f)
    val ambientShadow = tones.shadow.copy(alpha = tones.shadow.alpha * 0.34f)
    return this
        .shadow((depth * 0.82f).coerceAtLeast(2.dp), shape, clip = false,
            ambientColor = ambientShadow, spotColor = ambientShadow)
        .shadow((depth * 0.32f).coerceAtLeast(1.dp), shape, clip = false,
            ambientColor = softShadow, spotColor = softShadow)
        .background(Brush.verticalGradient(listOf(domeTop, domeMid, domeBottom)), shape)
        .clip(shape)
        .drawWithCache {
            val upperDome = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = if (dark) 0.025f else 0.055f), Color.Transparent),
                center = Offset(size.width * 0.30f, size.height * 0.08f),
                radius = size.maxDimension * 0.92f
            )
            onDrawWithContent {
                drawContent()
                drawRect(brush = upperDome)
            }
        }
}

@Composable
fun Modifier.clayInset(shape: Shape = RoundedCornerShape(YksTokens.Shape.pill)): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val well = lerp(colors.background, Color.Black, if (dark) 0.16f else 0.018f)
    val lip = lerp(colors.background, colors.surface, if (dark) 0.10f else 0.22f)
    return this.background(Brush.verticalGradient(listOf(well, lip)), shape)
}


@Composable
fun Modifier.clayCanvas(): Modifier {
    val c = MaterialTheme.colorScheme
    val dark = c.background.luminance() < 0.5f
    val upper = lerp(c.background, c.surface, if (dark) 0.18f else 0.42f)
    val lower = lerp(c.background, c.surface, if (dark) 0.04f else 0.12f)
    return this.fillMaxSize().background(Brush.verticalGradient(listOf(upper, lower)))
}
