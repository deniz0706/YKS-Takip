package com.deniz0706.ykstakip.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deniz0706.ykstakip.ui.theme.YksSpacing
import com.deniz0706.ykstakip.ui.theme.YksShape
import com.deniz0706.ykstakip.ui.theme.YksMotion
import com.deniz0706.ykstakip.ui.theme.YksText
import com.deniz0706.ykstakip.ui.theme.clayRaised
import com.deniz0706.ykstakip.ui.theme.clayInset

/** Shared, borderless visual primitives used by every main screen. */
@Composable
fun DashboardPageHeader(eyebrow: String, title: String, subtitle: String, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(top = YksSpacing.xs, bottom = YksSpacing.xxs),
        verticalArrangement = Arrangement.spacedBy(YksSpacing.xxs)) {
        Text(eyebrow.uppercase(), color = c.primary, style = MaterialTheme.typography.labelSmall,
            letterSpacing = 1.7.sp, fontWeight = FontWeight.Bold)
        Text(title, color = c.onSurface, style = YksText.pageTitle)
        Text(subtitle, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, lineHeight = 21.sp)
    }
}

@Composable
fun DashboardPanel(modifier: Modifier = Modifier, accent: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(YksShape.panel)
    val fill = if (accent) Brush.linearGradient(
        listOf(c.primary.copy(alpha = 0.14f), c.secondary.copy(alpha = 0.045f), c.surfaceContainerHigh)
    ) else Brush.linearGradient(listOf(c.surfaceContainerLow, c.surfaceContainerLow))
    Column(
        modifier = modifier
            .clayRaised(shape = shape, depth = if (accent) 12.dp else 9.dp,
                tint = if (accent) c.primaryContainer else c.surfaceContainerLow)
            .clip(shape)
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

@Composable
fun DashboardProgress(fraction: Float, modifier: Modifier = Modifier, foreground: Color = MaterialTheme.colorScheme.primary) {
    val c = MaterialTheme.colorScheme
    val progress = remember { Animatable(0f) }
    val target = fraction.coerceIn(0f, 1f)
    LaunchedEffect(target) { progress.animateTo(target, tween(YksMotion.progressMs)) }
    Box(
        modifier.height(13.dp)
            .clayInset(shape = RoundedCornerShape(100.dp))
            .padding(2.dp)
            .drawWithCache {
                val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                val fill = Brush.verticalGradient(listOf(foreground.copy(alpha = 0.78f), foreground,
                    foreground.copy(alpha = 0.82f)))
                onDrawBehind {
                    if (progress.value > 0f) {
                        drawRoundRect(brush = fill,
                            size = androidx.compose.ui.geometry.Size(size.width * progress.value, size.height),
                            cornerRadius = radius)
                        drawRoundRect(Color.White.copy(alpha = 0.22f),
                            size = androidx.compose.ui.geometry.Size(size.width * progress.value, size.height * 0.28f),
                            cornerRadius = radius)
                    }
                }
            }
    )
}

@Composable
fun DashboardRing(fraction: Float, center: String, modifier: Modifier = Modifier, caption: String = "",
    diameter: androidx.compose.ui.unit.Dp = 106.dp) {
    val c = MaterialTheme.colorScheme
    val progress = remember { Animatable(0f) }
    val target = fraction.coerceIn(0f, 1f)
    LaunchedEffect(target) { progress.animateTo(target, tween(YksMotion.emphasisMs + YksMotion.progressMs)) }
    val track = c.surfaceContainerHighest
    Box(
        modifier = modifier.size(diameter)
            .clayRaised(shape = CircleShape, depth = 12.dp, tint = c.surfaceContainer),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.fillMaxSize().padding(10.dp)
                .clayInset(shape = CircleShape)
                .padding(5.dp)
                .drawWithCache {
                    val strokeWidth = 10.dp.toPx()
                    val ringSize = androidx.compose.ui.geometry.Size(size.width - strokeWidth, size.height - strokeWidth)
                    val origin = androidx.compose.ui.geometry.Offset(strokeWidth / 2f, strokeWidth / 2f)
                    val style = Stroke(strokeWidth, cap = StrokeCap.Round)
                    onDrawBehind {
                        drawArc(Color.Black.copy(alpha = 0.10f), -90f, 360f, false,
                            topLeft = origin.copy(y = origin.y + 1.5.dp.toPx()), size = ringSize, style = style)
                        drawArc(track, -90f, 360f, false, topLeft = origin, size = ringSize, style = style)
                        drawArc(brush = Brush.sweepGradient(listOf(c.secondary, c.primary, c.tertiary, c.primary)),
                            startAngle = -90f, sweepAngle = 360f * progress.value, useCenter = false,
                            topLeft = origin, size = ringSize, style = style)
                        if (progress.value > 0f) drawArc(Color.White.copy(alpha = 0.30f), -90f,
                            (360f * progress.value).coerceAtMost(110f), false,
                            topLeft = origin.copy(y = origin.y - 1.dp.toPx()), size = ringSize,
                            style = Stroke(strokeWidth * 0.22f, cap = StrokeCap.Round))
                    }
                }
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(center, style = YksText.smallNumber, color = c.onSurface)
            if (caption.isNotEmpty()) Text(caption, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
    }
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
        modifier.fillMaxWidth()
            .clayRaised(shape = RoundedCornerShape(YksShape.card), depth = 7.dp, tint = c.surfaceContainerLow)
            .clip(RoundedCornerShape(YksShape.card))
            .padding(horizontal = 18.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = c.onSurface, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold)
        Text(description, color = c.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall, lineHeight = 19.sp)
    }
}
