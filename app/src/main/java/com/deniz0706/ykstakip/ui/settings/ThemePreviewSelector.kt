package com.deniz0706.ykstakip.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class PreviewOption(
    val id: String, val title: String, val subtitle: String,
    val background: Color, val surface: Color, val text: Color, val accent: Color,
    val splitPreview: Boolean = false
)

/** Adaptive, tappable theme gallery. Each preview reflects its real palette. */
@Composable
fun ThemePreviewSelector(
    selected: String,
    totalXp: Int = 0,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    // Observe UI configuration changes, but read the application-level system
    // configuration: Activity uiMode is deliberately overridden for Aurora/Dark.
    val appContext = LocalContext.current.applicationContext
    val systemDark = (appContext.resources.configuration.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val options = listOf(
        PreviewOption("light", "Açık", "Ferahlık",
            Color(0xFFF3F5F2), Color(0xFFFBFCFA), Color(0xFF202925), Color(0xFF28685D)),
        PreviewOption("dark", "Koyu", "Grafit",
            Color(0xFF0D1012), Color(0xFF171B1D), Color(0xFFF0F2EF), Color(0xFFA9C9B9)),
        PreviewOption("aurora", "Aurora", "Lacivert · mint",
            Color(0xFF0B1220), Color(0xFF172337), Color(0xFFF3F8FF), Color(0xFF57D6C1)),
        PreviewOption("lavender", "Lavanta", "Yumuşak mor",
            Color(0xFFF7F4FC), Color(0xFFFFFCFF), Color(0xFF292333), Color(0xFF8064B5)),
        PreviewOption("mint", "Nane", "Pastel yeşil",
            Color(0xFFF1F8F4), Color(0xFFFBFFFC), Color(0xFF1E3027), Color(0xFF36866A)),
        PreviewOption("ocean", "Okyanus", "Derin mavi",
            Color(0xFF101A2B), Color(0xFF19283D), Color(0xFFF0F5FF), Color(0xFF75A7F7)),
        PreviewOption("rose", "Gül", "Bordo · pudra",
            Color(0xFF1C151A), Color(0xFF292027), Color(0xFFF8F0F4), Color(0xFFD48BA8)),
        PreviewOption("system", "Sistem", "Otomatik",
            if (systemDark) Color(0xFF0D1012) else Color(0xFFF3F5F2),
            if (systemDark) Color(0xFF171B1D) else Color(0xFFFBFCFA),
            if (systemDark) Color(0xFFF0F2EF) else Color(0xFF202925),
            if (systemDark) Color(0xFFA9C9B9) else Color(0xFF28685D),
            splitPreview = true)
    )
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 840.dp) 4 else 2
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { option ->
                    val isSelected = selected == option.id
                    val unlockXp = when (option.id) {
                        "lavender" -> 500
                        "mint" -> 1000
                        "ocean" -> 2000
                        "rose" -> 3000
                        else -> 0
                    }
                    val unlocked = totalXp >= unlockXp || isSelected
                    Column(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(19.dp))
                            .background(if (isSelected) scheme.primaryContainer else scheme.surfaceContainerLow)
                            .clickable(enabled = unlocked) { onSelect(option.id) }
                            .padding(9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(94.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(option.background)
                        ) {
                            if (option.splitPreview) {
                                Box(Modifier.align(Alignment.CenterEnd)
                                    .fillMaxWidth(.5f).fillMaxHeight()
                                    .background(if (systemDark) Color(0xFFF5F7FC) else Color(0xFF090B10)))
                            }
                            Column(Modifier.fillMaxSize().padding(10.dp)) {
                                Text("YKS", color = option.text, fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold, lineHeight = 12.sp)
                                Spacer(Modifier.height(7.dp))
                                Box(Modifier.fillMaxWidth().height(13.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(option.surface)) {
                                    Box(Modifier.fillMaxWidth(.6f).fillMaxHeight()
                                        .background(option.accent.copy(alpha = .87f)))
                                }
                                Spacer(Modifier.height(8.dp))
                                Canvas(Modifier.fillMaxWidth().weight(1f)) {
                                    val line = Path().apply {
                                        moveTo(0f, size.height * .88f)
                                        cubicTo(
                                            size.width * .10f, size.height * .72f,
                                            size.width * .13f, size.height * .53f,
                                            size.width * .2f, size.height * .56f
                                        )
                                        cubicTo(
                                            size.width * .30f, size.height * .60f,
                                            size.width * .34f, size.height * .78f,
                                            size.width * .43f, size.height * .7f
                                        )
                                        cubicTo(
                                            size.width * .57f, size.height * .57f,
                                            size.width * .62f, size.height * .25f,
                                            size.width * .72f, size.height * .22f
                                        )
                                        cubicTo(
                                            size.width * .83f, size.height * .19f,
                                            size.width * .91f, size.height * .16f,
                                            size.width, size.height * .14f
                                        )
                                    }
                                    drawPath(line, option.accent, style = Stroke(2.3.dp.toPx()))
                                    drawCircle(option.accent, radius = 3.dp.toPx(),
                                        center = Offset(size.width, size.height * .14f))
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            when {
                                isSelected -> "✓ ${option.title}"
                                unlocked -> option.title
                                else -> "🔒 ${option.title}"
                            },
                            color = if (unlocked) scheme.onSurface else scheme.onSurfaceVariant,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (unlocked) option.subtitle else "$unlockXp XP gerekli · $totalXp XP",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        }
    }
}
