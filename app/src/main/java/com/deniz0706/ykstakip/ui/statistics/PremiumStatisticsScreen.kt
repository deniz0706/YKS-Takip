package com.deniz0706.ykstakip.ui.statistics

import com.deniz0706.ykstakip.ui.theme.clayCanvas
import com.deniz0706.ykstakip.ui.theme.clayRaised
import com.deniz0706.ykstakip.ui.theme.clayEnter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.ui.components.DashboardRing
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.ui.theme.YksTokens
import com.deniz0706.ykstakip.ui.theme.YksText
import com.deniz0706.ykstakip.util.Fmt

/** Premium statistics and analytics screen for YKS Takip 4.0. */
@Composable
fun PremiumStatisticsScreen(
    exams: List<Exam>,
    obp: Double?,
    targetTyt: Float?,
    targetAyt: Float?
) {
    val c = MaterialTheme.colorScheme
    var selectedRange by remember { mutableStateOf("10") }
    val selectedWindow = when (selectedRange) {
        "7" -> 7
        "10" -> 10
        "30" -> 30
        else -> Int.MAX_VALUE
    }
    val tytExams = exams.filter { it.type.label == "TYT" }.sortedBy { it.date }
    val aytExams = exams.filter { it.type.label == "AYT" }.sortedBy { it.date }
    val aytFields = remember(aytExams) { aytExams.mapNotNull { it.aytField }.distinct() }

    val tytAverage = remember(tytExams) {
        if (tytExams.isNotEmpty()) tytExams.map { it.totalNet }.average() else 0.0
    }
    val aytAverage = remember(aytExams) {
        if (aytExams.isNotEmpty()) aytExams.map { it.totalNet }.average() else 0.0
    }
    val tytBest = remember(tytExams) { tytExams.maxOfOrNull { it.totalNet } }
    val aytBest = remember(aytExams) { aytExams.maxOfOrNull { it.totalNet } }

    LazyColumn(
        modifier = Modifier.clayCanvas(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = YksTokens.Space.pageHorizontal,
            vertical = YksTokens.Space.pageVertical
        ),
        verticalArrangement = Arrangement.spacedBy(YksTokens.Space.section)
    ) {
        // Header
        item {
            PremiumSectionHeader(
                title = "İstatistikler",
                subtitle = "${exams.size} deneme · OBP: ${Fmt.net(obp)}",
                colorScheme = c
            )
        }

        // Responsive overview metrics: two columns on phones, three on wide screens.
        item {
            PremiumStatGrid(
                tiles = listOf(
                    PremiumStatData("Toplam Deneme", exams.size.toString(), "kayıtlı sınav", c.primary),
                    PremiumStatData("TYT En İyi", Fmt.net(tytBest), "kişisel rekor", c.secondary),
                    PremiumStatData("AYT En İyi", Fmt.net(aytBest), "kişisel rekor", c.tertiary)
                )
            )
        }

        item { Spacer(modifier = Modifier.height(YksTokens.Space.md)) }

        // Targets section
        item {
            PremiumTargetsCard(
                targetTyt = targetTyt,
                targetAyt = targetAyt,
                obp = obp,
                tytAverage = tytAverage,
                aytAverage = aytAverage
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Analiz aralığı", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("7", "10", "30", "Tümü").forEach { option ->
                        FilterChip(
                            selected = selectedRange == option,
                            onClick = { selectedRange = option },
                            label = { Text(option) }
                        )
                    }
                }
            }
        }

        item { PremiumIntelligenceCard(exams = exams, type = ExamType.TYT, window = selectedWindow) }
        items(aytFields) { field ->
            PremiumIntelligenceCard(exams = exams, type = ExamType.AYT, aytField = field, window = selectedWindow)
        }

        item { Spacer(modifier = Modifier.height(YksTokens.Space.md)) }

        // Recent exams trend
        item {
            PremiumRecentTrendCard(
                exams = exams.sortedBy { it.date },
                selectedRange = selectedRange
            )
        }

        item { Spacer(modifier = Modifier.height(120.dp)) }
    }
}

@Composable
private fun PremiumSectionHeader(
    title: String,
    subtitle: String,
    colorScheme: ColorScheme
) {
    val c = colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = YksText.pageTitle,
                color = c.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant
            )
        }
    }
}

private data class PremiumStatData(
    val label: String,
    val value: String,
    val detail: String,
    val accent: Color
)

@Composable
private fun PremiumStatGrid(tiles: List<PremiumStatData>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = 2
        Column(verticalArrangement = Arrangement.spacedBy(YksTokens.Space.md)) {
            tiles.chunked(columns).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(YksTokens.Space.md)
                ) {
                    row.forEach { tile ->
                        PremiumStatTile(
                            label = tile.label,
                            value = tile.value,
                            detail = tile.detail,
                            accent = tile.accent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun PremiumStatTile(
    label: String,
    value: String,
    detail: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clayEnter().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 10.dp, tint = c.surfaceContainerLow)
            .padding(YksTokens.Space.cardContent)
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = accent,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = detail, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
    }
}

@Composable
private fun PremiumTargetsCard(
    targetTyt: Float?,
    targetAyt: Float?,
    obp: Double?,
    tytAverage: Double,
    aytAverage: Double
) {
    val c = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().clayEnter().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 8.dp),
        shape = RoundedCornerShape(YksTokens.Shape.panel),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 0.dp),

        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(YksTokens.Space.cardContent)
        ) {
            Text(
                text = "Hedefler ve İlerleme",
                style = MaterialTheme.typography.labelLarge,
                color = c.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            PremiumProgressGrid(
                tiles = listOf(
                    PremiumProgressData("TYT Hedef Neti", tytAverage, targetTyt?.toDouble(), "net", "0–120", 120.0, c.primary),
                    PremiumProgressData("AYT Hedef Neti", aytAverage, targetAyt?.toDouble(), "net", "0–80", 80.0, c.secondary)
                ) + listOfNotNull(
                    obp?.let { PremiumProgressData("OBP", it, null, "", "0–100", 100.0, c.tertiary) }
                )
            )
        }
    }
}

private data class PremiumProgressData(
    val label: String,
    val current: Double,
    val target: Double?,
    val unit: String,
    val range: String,
    val maxValue: Double,
    val accent: Color
)

@Composable
private fun PremiumProgressGrid(tiles: List<PremiumProgressData>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 840.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(YksTokens.Space.md)) {
            tiles.chunked(columns).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(YksTokens.Space.md)
                ) {
                    row.forEach { tile ->
                        PremiumProgressTile(
                            label = tile.label,
                            current = tile.current,
                            target = tile.target,
                            unit = tile.unit,
                            range = tile.range,
                            maxValue = tile.maxValue,
                            accent = tile.accent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun PremiumProgressTile(
    label: String,
    current: Double,
    target: Double?,
    unit: String,
    range: String,
    maxValue: Double,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    val denominator = target?.takeIf { it > 0 } ?: maxValue
    val progress = (current / denominator).coerceIn(0.0, 1.0)

    Row(
        modifier = modifier
            .clayEnter().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.card), depth = 7.dp, tint = c.surfaceContainerLow)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = Fmt.net(current) + (if (unit.isNotBlank()) " $unit" else ""),
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (target != null) "Hedef: ${Fmt.net(target)}" else range,
                style = MaterialTheme.typography.labelSmall,
                color = c.onSurfaceVariant
            )
        }
        DashboardRing(
            fraction = progress.toFloat(),
            center = "${(progress * 100).toInt()}%",
            caption = if (target != null) "HEDEF" else if (unit.isBlank()) "PUAN" else "TAVAN",
            diameter = 68.dp
        )
    }
}

@Composable
private fun PremiumRecentTrendCard(
    exams: List<Exam>,
    selectedRange: String
) {
    val c = MaterialTheme.colorScheme
    var selectedFilter by remember { mutableStateOf("TYT") }
    var showAllExams by remember(selectedFilter, selectedRange) { mutableStateOf(false) }
    val filteredExams = remember(exams, selectedFilter) {
        when (selectedFilter) {
            "AYT" -> exams.filter { it.type == ExamType.AYT }
            else -> exams.filter { it.type == ExamType.TYT }
        }
    }
    val chartExams = remember(filteredExams, selectedRange) {
        when (selectedRange) {
            "7" -> filteredExams.takeLast(7)
            "10" -> filteredExams.takeLast(10)
            "30" -> filteredExams.takeLast(30)
            else -> filteredExams
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth().clayEnter().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 8.dp),
        shape = RoundedCornerShape(YksTokens.Shape.panel),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 0.dp),

        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(YksTokens.Space.cardContent)
        ) {
            Text(
                text = "Son Denemeler",
                style = MaterialTheme.typography.labelLarge,
                color = c.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("TYT", "AYT").forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            val chronological = chartExams
            if (chronological.size >= 2) {
                PremiumStatisticsTrendChart(chronological)
                Spacer(modifier = Modifier.height(18.dp))
            }

            if (chartExams.isEmpty()) {
                Text(
                    text = if (exams.isEmpty()) "Henüz deneme kaydı yok" else "Bu filtrede deneme bulunamadı",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val visibleExams = if (showAllExams) chartExams.asReversed() else chartExams.asReversed().take(5)
                    visibleExams.forEach { exam ->
                        PremiumTrendRow(exam = exam, colorScheme = c)
                    }
                    if (chartExams.size > 5) {
                        TextButton(onClick = { showAllExams = !showAllExams }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (showAllExams) "Daha az göster" else "Tüm ${chartExams.size} denemeyi göster")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PremiumStatisticsTrendChart(exams: List<Exam>) {
    val c = MaterialTheme.colorScheme
    val values = exams.map { it.totalNet.toFloat() }
    val low = values.minOrNull() ?: 0f
    val high = values.maxOrNull() ?: 1f
    val range = (high - low).coerceAtLeast(1f)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Net gelişimi", style = MaterialTheme.typography.labelLarge, color = c.onSurface)
            Text("Son ${values.size} deneme", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier.fillMaxWidth().height(112.dp)
                .semantics {
                    contentDescription = "Son ${values.size} denemenin net gelişim grafiği. En düşük ${Fmt.net(low.toDouble())}, en yüksek ${Fmt.net(high.toDouble())} net."
                }
        ) {
            val inset = 8.dp.toPx()
            val chartWidth = size.width - inset * 2
            val chartHeight = size.height - inset * 2
            repeat(3) { index ->
                val y = inset + chartHeight * index / 2f
                drawLine(
                    color = c.outlineVariant.copy(alpha = 0.55f),
                    start = androidx.compose.ui.geometry.Offset(inset, y),
                    end = androidx.compose.ui.geometry.Offset(size.width - inset, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            val points = values.mapIndexed { index, value ->
                androidx.compose.ui.geometry.Offset(
                    x = inset + chartWidth * index / (values.lastIndex).coerceAtLeast(1),
                    y = inset + chartHeight * (1f - (value - low) / range)
                )
            }
            val path = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (index in 1 until points.size) {
                    val previous = points[index - 1]
                    val current = points[index]
                    val middle = (previous.x + current.x) / 2f
                    cubicTo(middle, previous.y, middle, current.y, current.x, current.y)
                }
            }
            val area = Path().apply {
                addPath(path)
                lineTo(points.last().x, size.height - inset)
                lineTo(points.first().x, size.height - inset)
                close()
            }
            drawPath(
                area,
                brush = Brush.verticalGradient(
                    listOf(c.primary.copy(alpha = 0.20f), c.primary.copy(alpha = 0.055f), Color.Transparent),
                    startY = inset,
                    endY = size.height - inset
                )
            )
            // Broad rounded body with a quiet underside: a molded ridge, not a glass filament.
            drawPath(path, color = Color.Black.copy(alpha = 0.075f),
                style = Stroke(width = 20.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path, color = c.primary.copy(alpha = 0.17f),
                style = Stroke(width = 17.dp.toPx(), cap = StrokeCap.Round))
            drawPath(
                path,
                brush = Brush.verticalGradient(
                    listOf(
                        androidx.compose.ui.graphics.lerp(c.primary, Color.White, 0.09f),
                        c.primary,
                        androidx.compose.ui.graphics.lerp(c.primary, Color.Black, 0.08f)
                    ),
                    startY = 0f,
                    endY = size.height
                ),
                style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(path, color = Color.White.copy(alpha = 0.15f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
            val last = points.last()
            drawCircle(c.primary.copy(alpha = 0.12f), radius = 10.dp.toPx(), center = last)
            drawCircle(Color.Black.copy(alpha = 0.08f), radius = 7.dp.toPx(),
                center = last + androidx.compose.ui.geometry.Offset(0f, 1.5.dp.toPx()))
            drawCircle(c.primary, radius = 5.dp.toPx(), center = last)
            drawCircle(Color.White.copy(alpha = 0.30f), radius = 1.6.dp.toPx(),
                center = last + androidx.compose.ui.geometry.Offset(-1.2.dp.toPx(), -1.2.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(exams.first().date, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            Text(exams.last().date, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun PremiumTrendRow(exam: Exam, colorScheme: ColorScheme) {
    val c = colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = exam.date,
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSurfaceVariant,
            modifier = Modifier.width(70.dp)
        )
        Text(
            text = "${exam.type.label} · ${exam.title}",
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSurface,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = Fmt.net(exam.totalNet),
            style = MaterialTheme.typography.headlineMedium,
            color = c.primary,
            fontWeight = FontWeight.Bold
        )
    }
}
