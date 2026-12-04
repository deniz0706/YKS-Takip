package com.deniz0706.ykstakip.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deniz0706.ykstakip.ui.theme.YksShape
import com.deniz0706.ykstakip.ui.theme.YksSpacing
import com.deniz0706.ykstakip.ui.theme.YksText
import com.deniz0706.ykstakip.ui.theme.clayInset
import com.deniz0706.ykstakip.ui.theme.clayRaised
import com.deniz0706.ykstakip.ui.theme.clayEnter
import com.deniz0706.ykstakip.ui.theme.clayFloat
import com.deniz0706.ykstakip.ui.theme.squishy
import kotlin.math.cos
import kotlin.math.sin

/** Shared clay visual primitives used by every main screen. */
@Composable
fun DashboardPageHeader(eyebrow: String, title: String, subtitle: String, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().clayEnter(0).padding(top = YksSpacing.xs, bottom = YksSpacing.xxs),
        verticalArrangement = Arrangement.spacedBy(YksSpacing.xxs)) {
        Text(eyebrow.uppercase(), color = c.primary, style = MaterialTheme.typography.labelSmall,
            letterSpacing = 1.7.sp, fontWeight = FontWeight.Bold)
        Text(title, color = c.onSurface, style = YksText.pageTitle)
        Text(subtitle, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, lineHeight = 21.sp)
    }
}

/** Raised clay panel. Pass [onClick] to make it squish like jelly when pressed. */
@Composable
fun DashboardPanel(
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(YksShape.panel)
    val base = (if (onClick != null) modifier.squishy(onClick = onClick) else modifier).clayEnter()
    Column(
        modifier = base
            .clayRaised(shape = shape, depth = if (accent) 12.dp else 9.dp,
                tint = if (accent) c.primaryContainer else c.surfaceContainerLow)
            .padding(YksSpacing.cardContent),
        content = { CompositionLocalProvider(LocalContentColor provides c.onSurface) { content() } }
    )
}

@Composable
fun DashboardMetric(label: String, value: String, modifier: Modifier = Modifier, detail: String? = null,
    color: Color = MaterialTheme.colorScheme.onSurface) {
    val c = MaterialTheme.colorScheme
    DashboardPanel(modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant,
            letterSpacing = 1.1.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(9.dp))
        Text(value, style = YksText.statNumber, color = color, maxLines = 1)
        if (detail != null) {
            Spacer(Modifier.height(6.dp))
            Text(detail, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 2)
        }
    }
}

/** Squishy progress bar: a glossy jelly tube that springs to its value. */
@Composable
fun DashboardProgress(fraction: Float, modifier: Modifier = Modifier, foreground: Color = MaterialTheme.colorScheme.primary) {
    val progress = remember { Animatable(0f) }
    val target = fraction.coerceIn(0f, 1f)
    LaunchedEffect(target) { progress.animateTo(target, spring(dampingRatio = 0.6f, stiffness = 90f)) }
    Box(
        modifier.height(16.dp).clayEnter(1)
            .clayInset(shape = RoundedCornerShape(100.dp))
            .padding(2.dp)
            .drawWithCache {
                val radius = CornerRadius(size.height / 2f)
                val fill = Brush.verticalGradient(listOf(foreground.copy(alpha = 0.78f), foreground,
                    foreground.copy(alpha = 0.82f)))
                onDrawBehind {
                    val shown = progress.value.coerceIn(0f, 1f)
                    if (shown > 0f) {
                        val width = (size.width * shown).coerceAtLeast(size.height)
                        drawRoundRect(brush = fill, size = Size(width, size.height), cornerRadius = radius)
                        drawRoundRect(Color.White.copy(alpha = 0.26f),
                            topLeft = Offset(size.height * 0.25f, size.height * 0.12f),
                            size = Size((width - size.height * 0.5f).coerceAtLeast(0f), size.height * 0.26f),
                            cornerRadius = radius)
                    }
                }
            }
    )
}

/**
 * One 3D jelly tube: groove, drop shadow, glow, gradient body, top gloss and a
 * glossy end knob. Shadows always fall straight down in screen space.
 */
private fun DrawScope.clayTube(
    origin: Offset,
    ringSize: Size,
    strokePx: Float,
    progress: Float,
    tubeBrush: Brush,
    grooveColor: Color,
    glow: Color,
    pivot: Offset
) {
    val round = Stroke(strokePx, cap = StrokeCap.Round)
    // Recessed channel and offset shadow make the ring feel molded, not flat.
    // A soft underside gives the tube height; avoid a dark engraved groove.
    drawArc(Color.Black.copy(alpha = 0.075f), -90f, 360f, false,
        topLeft = origin + Offset(0f, strokePx * 0.16f), size = ringSize,
        style = Stroke(strokePx * 1.10f, cap = StrokeCap.Round))
    drawArc(grooveColor.copy(alpha = 0.16f), -90f, 360f, false,
        topLeft = origin, size = ringSize, style = Stroke(strokePx * 1.00f, cap = StrokeCap.Round))
    val sweep = (360f * progress).coerceIn(0f, 360f)
    if (sweep < 0.5f) return
    drawArc(glow.copy(alpha = 0.09f), -90f, sweep, false, topLeft = origin, size = ringSize,
        style = Stroke(strokePx * 1.48f, cap = StrokeCap.Round))
    drawArc(Color.Black.copy(alpha = 0.10f), -90f, sweep, false,
        topLeft = origin + Offset(0f, strokePx * 0.15f), size = ringSize,
        style = Stroke(strokePx * 1.06f, cap = StrokeCap.Round))
    rotate(-90f, pivot) {
        drawArc(tubeBrush, 0f, sweep, false, topLeft = origin, size = ringSize,
            style = Stroke(strokePx * 0.96f, cap = StrokeCap.Round))
    }
    drawArc(Color.White.copy(alpha = 0.13f), -90f, sweep.coerceAtMost(150f), false,
        topLeft = origin + Offset(0f, -strokePx * 0.12f), size = ringSize,
        style = Stroke(strokePx * 0.16f, cap = StrokeCap.Round))
    val angle = Math.toRadians((sweep - 90f).toDouble())
    val radius = ringSize.width / 2f
    val knob = Offset(pivot.x + radius * cos(angle).toFloat(), pivot.y + radius * sin(angle).toFloat())
    drawCircle(Color.Black.copy(alpha = 0.12f), radius = strokePx * 0.54f,
        center = knob + Offset(0f, strokePx * 0.18f))
    drawCircle(glow.copy(alpha = 0.94f), radius = strokePx * 0.50f, center = knob)
    drawCircle(Color.White.copy(alpha = 0.22f), radius = strokePx * 0.18f,
        center = knob + Offset(-strokePx * 0.16f, -strokePx * 0.18f))
}

/** Single 3D jelly ring on a raised clay disc. The sweep springs with a little overshoot. */
@Composable
fun DashboardRing(fraction: Float, center: String, modifier: Modifier = Modifier, caption: String = "",
    diameter: Dp = 106.dp) {
    val c = MaterialTheme.colorScheme
    val progress = remember { Animatable(0f) }
    val target = fraction.coerceIn(0f, 1f)
    LaunchedEffect(target) { progress.animateTo(target, spring(dampingRatio = 0.62f, stiffness = 70f)) }
    val groove = c.surfaceDim
    Box(
        modifier = modifier.size(diameter).clayEnter().clayFloat(amplitudeDp = 1.4f, periodMs = 3600),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.fillMaxSize().padding(7.dp).drawWithCache {
                val stroke = 11.dp.toPx()
                val ringSize = Size(size.width - stroke, size.height - stroke)
                val origin = Offset(stroke / 2f, stroke / 2f)
                val pivot = Offset(size.width / 2f, size.height / 2f)
                val baseTube = c.primary
                val tube = Brush.sweepGradient(
                    listOf(
                        lerp(baseTube, Color.White, 0.10f),
                        baseTube,
                        lerp(baseTube, Color.Black, 0.08f),
                        baseTube
                    ), pivot
                )
                onDrawBehind {
                    clayTube(origin, ringSize, stroke, progress.value, tube, groove, c.primary, pivot)
                }
            }
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                center,
                style = MaterialTheme.typography.titleMedium,
                color = c.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            if (caption.isNotEmpty()) Text(
                caption,
                style = MaterialTheme.typography.labelSmall,
                color = c.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/** Two concentric 3D jelly rings (outer + inner) with a content slot in the middle. */
@Composable
fun ClayDualRing(
    outer: Float,
    inner: Float,
    outerColor: Color,
    innerColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val c = MaterialTheme.colorScheme
    val outerProgress = remember { Animatable(0f) }
    val innerProgress = remember { Animatable(0f) }
    LaunchedEffect(outer) { outerProgress.animateTo(outer.coerceIn(0f, 1f), spring(dampingRatio = 0.6f, stiffness = 70f)) }
    LaunchedEffect(inner) { innerProgress.animateTo(inner.coerceIn(0f, 1f), spring(dampingRatio = 0.6f, stiffness = 70f)) }
    val groove = c.surfaceDim
    Box(
        modifier = modifier.aspectRatio(1f).clayEnter().clayFloat(amplitudeDp = 1.8f, periodMs = 3900).drawWithCache {
            val dim = size.minDimension
            val outerStroke = dim * 0.115f
            val innerStroke = dim * 0.085f
            val gap = dim * 0.05f
            val pivot = Offset(size.width / 2f, size.height / 2f)
            val outerDiameter = dim - outerStroke
            val outerSize = Size(outerDiameter, outerDiameter)
            val outerOrigin = Offset((size.width - outerDiameter) / 2f, (size.height - outerDiameter) / 2f)
            val innerDiameter = dim - (outerStroke + gap + innerStroke / 2f) * 2f
            val innerSize = Size(innerDiameter, innerDiameter)
            val innerOrigin = Offset((size.width - innerDiameter) / 2f, (size.height - innerDiameter) / 2f)
            val outerBrush = Brush.sweepGradient(
                listOf(outerColor.copy(alpha = 0.70f), outerColor, outerColor.copy(alpha = 0.70f)), pivot)
            val innerBrush = Brush.sweepGradient(
                listOf(innerColor.copy(alpha = 0.70f), innerColor, innerColor.copy(alpha = 0.70f)), pivot)
            onDrawBehind {
                clayTube(outerOrigin, outerSize, outerStroke, outerProgress.value, outerBrush, groove, outerColor, pivot)
                clayTube(innerOrigin, innerSize, innerStroke, innerProgress.value, innerBrush, groove, innerColor, pivot)
            }
        },
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** Shared section heading: consistent hierarchy across every main screen. */
@Composable
fun DashboardSectionHeading(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    trailing: String? = null
) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = c.onSurface, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            if (detail != null) Text(detail, color = c.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
        if (trailing != null) Text(trailing, color = c.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
    }
}

/** Calm empty state shared by charts, archives and filtered views. */
@Composable
fun DashboardEmptyState(
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxWidth().clayEnter(2)
            .clip(RoundedCornerShape(YksShape.card))
            .clayRaised(shape = RoundedCornerShape(YksShape.card), depth = 7.dp, tint = c.surfaceContainerLow)
            .padding(horizontal = 18.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = c.onSurface, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold)
        Text(description, color = c.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall, lineHeight = 19.sp)
    }
}
