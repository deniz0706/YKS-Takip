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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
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
import com.deniz0706.ykstakip.ui.components.ExamComparisonPanel
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.util.YksRankingEstimator
import com.deniz0706.ykstakip.ui.theme.YksTokens
import com.deniz0706.ykstakip.ui.theme.YksText
import com.deniz0706.ykstakip.util.Fmt
import kotlin.math.roundToInt
import com.deniz0706.ykstakip.data.YokAtlasProgramGroup
import com.deniz0706.ykstakip.data.YokAtlasProgramResult
import com.deniz0706.ykstakip.data.YokAtlasRepository

/** Premium statistics and analytics screen for YKS Takip 4.0. */
@Composable
fun PremiumStatisticsScreen(
    exams: List<Exam>,
    obp: Double?,
    targetTyt: Float?,
    targetAyt: Float?,
    previouslyPlaced: Boolean = false,
    onPreviouslyPlacedChange: (Boolean) -> Unit = {}
) {
    val c = MaterialTheme.colorScheme
    var selectedRange by remember { mutableStateOf("10") }
    var selectedStatisticsMode by remember { mutableStateOf("GENEL") }
    val selectedWindow = when (selectedRange) {
        "7" -> 7
        "10" -> 10
        "30" -> 30
        else -> Int.MAX_VALUE
    }
    val fullExams = exams.filterNot { it.isBranchExam }
    val branchExams = exams.filter { it.isBranchExam }.sortedBy { it.date }
    val tytExams = fullExams.filter { it.type.label == "TYT" }.sortedBy { it.date }
    val aytExams = fullExams.filter { it.type.label == "AYT" }.sortedBy { it.date }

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
                subtitle = "${fullExams.size} genel deneme · ${branchExams.size} branş denemesi · OBP: ${Fmt.net(obp)}",
                colorScheme = c
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedStatisticsMode == "GENEL",
                    onClick = { selectedStatisticsMode = "GENEL" },
                    label = { Text("Genel") }
                )
                FilterChip(
                    selected = selectedStatisticsMode == "BRANŞ",
                    onClick = { selectedStatisticsMode = "BRANŞ" },
                    label = { Text("Branş") }
                )
            }
        }

        if (selectedStatisticsMode == "BRANŞ") {
            item { BranchExamStatisticsCard(exams = branchExams) }
            item { Spacer(modifier = Modifier.height(120.dp)) }
        } else {
        // Responsive overview metrics: two columns on phones, three on wide screens.
        item {
            PremiumStatGrid(
                tiles = listOf(
                    PremiumStatData("Genel Deneme", fullExams.size.toString(), "TYT + AYT", c.primary),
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
                tytAverage = tytAverage,
                aytAverage = aytAverage
            )
        }

        item {
            PremiumRankingCard(
                exams = fullExams,
                obp = obp,
                previouslyPlaced = previouslyPlaced,
                onPreviouslyPlacedChange = onPreviouslyPlacedChange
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

        item {
            PremiumIntelligenceCard(
                exams = exams,
                window = selectedWindow
            )
        }

        item { Spacer(modifier = Modifier.height(YksTokens.Space.md)) }

        // Selectable head-to-head exam comparison.
        item {
            ExamComparisonPanel(
                exams = fullExams.sortedBy { it.date },
                modifier = Modifier.fillMaxWidth()
            )
        }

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
        // Use only as many columns as there are progress tiles. With TYT and AYT only,
        // this keeps both rings balanced and avoids an empty third slot on tablets.
        val columns = minOf(tiles.size.coerceAtLeast(1), if (maxWidth >= 840.dp) 3 else 2)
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

    Column(
        modifier = modifier
            .clayEnter().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.card), depth = 7.dp, tint = c.surfaceContainerLow)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.titleSmall, color = c.onSurface, fontWeight = FontWeight.SemiBold)
        Text(
            text = Fmt.net(current) + (if (unit.isNotBlank()) " $unit" else ""),
            style = MaterialTheme.typography.headlineSmall,
            color = accent,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = if (target != null) "Hedef: ${Fmt.net(target)} $unit" else "Üst sınır: $range",
            style = MaterialTheme.typography.labelSmall,
            color = c.onSurfaceVariant
        )
        DashboardRing(
            fraction = progress.toFloat(),
            center = "${(progress * 100).toInt()}%",
            caption = "",
            diameter = 104.dp
        )
        Text(
            text = if (target != null) "Hedefin ${(progress * 100).toInt()}%'si" else "Kapasite kullanımı",
            style = MaterialTheme.typography.labelMedium,
            color = c.onSurfaceVariant
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BranchExamStatisticsCard(exams: List<Exam>) {
    val c = MaterialTheme.colorScheme
    val subjectOptions = remember(exams) {
        exams.flatMap { exam ->
            exam.subjects.map { subject ->
                val field = exam.aytField?.name.orEmpty()
                val key = "${exam.type.name}|$field|${subject.subject}"
                val label = if (exam.type == ExamType.TYT) "TYT · ${subject.subject}"
                    else "AYT ${field.replace('_', ' ')} · ${subject.subject}"
                key to label
            }
        }.distinctBy { it.first }.sortedBy { it.second }
    }
    var selectedKey by remember(exams) {
        mutableStateOf(subjectOptions.firstOrNull()?.first.orEmpty())
    }
    val selected = remember(exams, selectedKey) {
        exams.filter { exam ->
            exam.subjects.any { subject ->
                "${exam.type.name}|${exam.aytField?.name.orEmpty()}|${subject.subject}" == selectedKey
            }
        }.sortedBy { it.date }
    }
    val average = if (selected.isEmpty()) 0.0 else selected.map { it.totalNet }.average()
    val best = selected.maxOfOrNull { it.totalNet }
    Card(
        modifier = Modifier.fillMaxWidth().clayEnter().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 8.dp),
        shape = RoundedCornerShape(YksTokens.Shape.panel),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Column(Modifier.padding(YksTokens.Space.cardContent), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Branş denemeleri", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            Text("${exams.size} kayıt · TYT/AYT genel denemelerinden bağımsız", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            if (exams.isEmpty()) {
                Text("Henüz branş denemesi kaydetmedin. Yeni deneme eklerken “Branş denemesi” seçeneğini kullanabilirsin.",
                    style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            } else {
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    subjectOptions.forEach { option ->
                        FilterChip(selected = selectedKey == option.first, onClick = { selectedKey = option.first }, label = { Text(option.second) })
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Ortalama", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                        Text(Fmt.net(average), style = MaterialTheme.typography.titleLarge, color = c.primary, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("En iyi", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                        Text(Fmt.net(best), style = MaterialTheme.typography.titleLarge, color = c.secondary, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Deneme", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                        Text(selected.size.toString(), style = MaterialTheme.typography.titleLarge, color = c.tertiary, fontWeight = FontWeight.Bold)
                    }
                }
                if (selected.size >= 2) PremiumStatisticsTrendChart(selected)
                selected.asReversed().take(5).forEach { PremiumTrendRow(it, c) }
            }
        }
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
            "AYT" -> exams.filter { !it.isBranchExam && it.type == ExamType.AYT }
            else -> exams.filter { !it.isBranchExam && it.type == ExamType.TYT }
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
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = exam.date,
                style = MaterialTheme.typography.labelSmall,
                color = c.onSurfaceVariant
            )
            Text(
                text = "${if (exam.isBranchExam) "BRANŞ · ${exam.type.label}" else exam.type.label} · ${exam.title}",
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        Text(
            text = Fmt.net(exam.totalNet),
            style = MaterialTheme.typography.titleMedium,
            color = c.primary,
            fontWeight = FontWeight.Bold
        )
    }
}


private data class RankingChartPoint(
    val date: String,
    val title: String,
    val rank: Int
)

/** Ranking estimate and interactive historical trend, driven by the calibrated ranking engine. */

private data class RankSimulationStep(
    val examLabel: String,
    val subject: String,
    val rankBefore: Int,
    val rankAfter: Int
)

private fun simulateAdditionalCorrectAnswerPlan(
    targetRank: Int,
    mode: String,
    currentRank: Int,
    latestTyt: Exam?,
    latestAyt: Exam?,
    obp: Double,
    previouslyPlaced: Boolean
): List<RankSimulationStep>? {
    if (currentRank <= targetRank) return emptyList()
    if (mode !in setOf("TYT", "SAY")) return null
    var simulatedTyt = latestTyt
    var simulatedAyt = latestAyt
    if (mode == "TYT" && simulatedTyt == null) return null
    if (mode == "SAY" && (simulatedTyt == null || simulatedAyt == null)) return null
    var rank = currentRank
    val steps = mutableListOf<RankSimulationStep>()
    data class Candidate(val isTyt: Boolean, val subjectIndex: Int, val rankAfter: Int)
    while (rank > targetRank && steps.size < 80) {
        val candidates = mutableListOf<Candidate>()
        val candidateExams = buildList {
            simulatedTyt?.let { add(true to it) }
            if (mode == "SAY") simulatedAyt?.let { add(false to it) }
        }
        for ((isTyt, exam) in candidateExams) {
            for ((index, subject) in exam.subjects.withIndex()) {
                if (subject.correct + subject.wrong >= subject.questionCount) continue
                val changed = exam.copy(subjects = exam.subjects.mapIndexed { subjectIndex, value ->
                    if (subjectIndex == index) value.copy(correct = value.correct + 1) else value
                })
                val candidateRank = if (mode == "TYT") {
                    YksRankingEstimator.estimateTyt(changed.toRankingEngineExam(), obp, previouslyPlaced)?.center
                } else if (isTyt) {
                    val ayt = simulatedAyt ?: continue
                    YksRankingEstimator.estimateAyt(
                        changed.toRankingEngineExam(), ayt.toRankingEngineExam(), obp,
                        com.deniz0706.ykstakip.domain.AytField.SAYISAL, previouslyPlaced
                    )?.center
                } else {
                    val tyt = simulatedTyt ?: continue
                    YksRankingEstimator.estimateAyt(
                        tyt.toRankingEngineExam(), changed.toRankingEngineExam(), obp,
                        com.deniz0706.ykstakip.domain.AytField.SAYISAL, previouslyPlaced
                    )?.center
                }
                if (candidateRank != null && candidateRank < rank) {
                    candidates.add(Candidate(isTyt, index, candidateRank))
                }
            }
        }
        val best = candidates.minByOrNull { it.rankAfter } ?: break
        val rankBefore = rank
        if (best.isTyt) {
            val exam = simulatedTyt ?: break
            val subjectName = exam.subjects[best.subjectIndex].subject
            simulatedTyt = exam.copy(subjects = exam.subjects.mapIndexed { index, subject ->
                if (index == best.subjectIndex) subject.copy(correct = subject.correct + 1) else subject
            })
            steps.add(RankSimulationStep("TYT", subjectName, rankBefore, best.rankAfter))
        } else {
            val exam = simulatedAyt ?: break
            val subjectName = exam.subjects[best.subjectIndex].subject
            simulatedAyt = exam.copy(subjects = exam.subjects.mapIndexed { index, subject ->
                if (index == best.subjectIndex) subject.copy(correct = subject.correct + 1) else subject
            })
            steps.add(RankSimulationStep("AYT Sayısal", subjectName, rankBefore, best.rankAfter))
        }
        rank = best.rankAfter
    }
    return if (rank <= targetRank) steps else null
}

private fun simulateAdditionalCorrectAnswers(
    targetRank: Int,
    mode: String,
    currentRank: Int,
    latestTyt: Exam?,
    latestAyt: Exam?,
    obp: Double,
    previouslyPlaced: Boolean
): Int? = simulateAdditionalCorrectAnswerPlan(
    targetRank, mode, currentRank, latestTyt, latestAyt, obp, previouslyPlaced
)?.size

@Composable
fun PremiumRankingCard(
    exams: List<Exam>,
    obp: Double?,
    previouslyPlaced: Boolean,
    onPreviouslyPlacedChange: (Boolean) -> Unit
) {
    val backupContext = androidx.compose.ui.platform.LocalContext.current
    val backupRepository = remember(backupContext) {
        com.deniz0706.ykstakip.data.BackupTargetRepository(backupContext)
    }
    var backupTargets by remember(backupRepository) {
        mutableStateOf(backupRepository.getAll())
    }
    val c = MaterialTheme.colorScheme
    var selectedMode by rememberSaveable { mutableStateOf(backupRepository.selectedMode()) }
    var targetDepartment by remember(backupRepository, selectedMode) {
        mutableStateOf(backupRepository.primaryTarget(selectedMode)?.name.orEmpty())
    }
    var targetRankText by remember(backupRepository, selectedMode) {
        mutableStateOf(backupRepository.primaryTarget(selectedMode)?.targetRank?.toString().orEmpty())
    }
    var showYokAtlasPicker by remember { mutableStateOf(false) }
    var showBackupYokAtlasPicker by remember { mutableStateOf(false) }
    val tytExams = remember(exams) { exams.filter { !it.isBranchExam && it.type == ExamType.TYT }.sortedBy { it.date } }
    val sayExams = remember(exams) {
        exams.filter { !it.isBranchExam && it.type == ExamType.AYT && it.aytField == AytField.SAYISAL }.sortedBy { it.date }
    }
    val latestTyt = tytExams.lastOrNull()
    val latestSay = sayExams.lastOrNull()
    val tytEstimate = remember(latestTyt, obp, previouslyPlaced) {
        if (latestTyt != null && obp != null) YksRankingEstimator.estimateTyt(latestTyt.toRankingEngineExam(), obp, previouslyPlaced) else null
    }
    val sayEstimate = remember(latestTyt, latestSay, obp, previouslyPlaced) {
        if (latestTyt != null && latestSay != null && obp != null) {
            YksRankingEstimator.estimateAyt(latestTyt.toRankingEngineExam(), latestSay.toRankingEngineExam(), obp, com.deniz0706.ykstakip.domain.AytField.SAYISAL, previouslyPlaced)
        } else null
    }
    val history = remember(tytExams, sayExams, obp, selectedMode, previouslyPlaced) {
        when {
            obp == null -> emptyList()
            selectedMode == "TYT" -> tytExams.mapNotNull { exam ->
                YksRankingEstimator.estimateTyt(exam.toRankingEngineExam(), obp, previouslyPlaced)?.let {
                    RankingChartPoint(exam.date, exam.title, it.center)
                }
            }
            selectedMode == "SAY" -> sayExams.mapNotNull { ayt ->
                val pairedTyt = tytExams.lastOrNull { it.date <= ayt.date } ?: return@mapNotNull null
                YksRankingEstimator.estimateAyt(pairedTyt.toRankingEngineExam(), ayt.toRankingEngineExam(), obp, com.deniz0706.ykstakip.domain.AytField.SAYISAL, previouslyPlaced)?.let {
                    RankingChartPoint(ayt.date, ayt.title, it.center)
                }
            }
            else -> emptyList()
        }
    }
    val currentEstimate = when (selectedMode) {
        "TYT" -> tytEstimate
        "SAY" -> sayEstimate
        else -> null
    }
    val targetRank = targetRankText.filter(Char::isDigit).toIntOrNull()?.takeIf { it > 0 }
    val oneNetImpacts = remember(latestTyt, latestSay, obp, selectedMode, previouslyPlaced) {
        if (selectedMode !in setOf("TYT", "SAY")) return@remember emptyList()
        val activeExam = if (selectedMode == "TYT") latestTyt else latestSay
        if (activeExam == null || obp == null) emptyList() else activeExam.subjects.mapNotNull { subject ->
            if (subject.correct + subject.wrong >= subject.questionCount) return@mapNotNull null
            val changed = activeExam.copy(subjects = activeExam.subjects.map {
                if (it.subject == subject.subject) it.copy(correct = it.correct + 1) else it
            })
            val after = if (selectedMode == "TYT") {
                YksRankingEstimator.estimateTyt(changed.toRankingEngineExam(), obp, previouslyPlaced)?.center
            } else if (latestTyt != null) {
                YksRankingEstimator.estimateAyt(
                    latestTyt.toRankingEngineExam(), changed.toRankingEngineExam(), obp,
                    com.deniz0706.ykstakip.domain.AytField.SAYISAL, previouslyPlaced
                )?.center
            } else null
            val before = currentEstimate?.center
            if (after != null && before != null) subject.subject to (before - after).coerceAtLeast(0) else null
        }.sortedByDescending { it.second }
    }
    val simulatedPlan = remember(targetRank, currentEstimate, latestTyt, latestSay, obp, selectedMode, previouslyPlaced) {
        if (targetRank == null || currentEstimate == null || obp == null) null
        else simulateAdditionalCorrectAnswerPlan(
            targetRank = targetRank,
            mode = selectedMode,
            currentRank = currentEstimate.center,
            latestTyt = latestTyt,
            latestAyt = latestSay,
            obp = obp,
            previouslyPlaced = previouslyPlaced
        )
    }
    val simulatedExtraNets = simulatedPlan?.size
    val backupGaps = remember(backupTargets, tytEstimate, sayEstimate, latestTyt, latestSay, obp, previouslyPlaced) {
        backupTargets.associate { target ->
            val estimate = when (target.mode) {
                "TYT" -> tytEstimate
                "SAY" -> sayEstimate
                else -> null
            }
            target.id to if (estimate == null || obp == null) null else
                simulateAdditionalCorrectAnswers(
                    targetRank = target.targetRank,
                    mode = target.mode,
                    currentRank = estimate.center,
                    latestTyt = latestTyt,
                    latestAyt = latestSay,
                    obp = obp,
                    previouslyPlaced = previouslyPlaced
                )
        }
    }
    val chartPoints = remember(history, currentEstimate, selectedMode, latestTyt, latestSay) {
        val currentDate = if (selectedMode == "TYT") latestTyt?.date else latestSay?.date
        if (currentEstimate != null && currentDate != null &&
            (history.lastOrNull()?.date != currentDate || history.lastOrNull()?.rank != currentEstimate.center)
        ) {
            history + RankingChartPoint(currentDate, "Güncel tahmin", currentEstimate.center)
        } else history
    }
    var selectedIndex by remember(chartPoints, selectedMode) {
        mutableIntStateOf((chartPoints.lastIndex).coerceAtLeast(0))
    }
    val configuredExamDate = com.deniz0706.ykstakip.data.AppSettings.getExamDateMillis(backupContext)
        ?.let { millis ->
            runCatching {
                java.time.Instant.ofEpochMilli(millis)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            }.getOrNull()
        }
    val projectedRank = remember(history, configuredExamDate) {
        configuredExamDate?.let { targetDate ->
            com.deniz0706.ykstakip.util.RankTrendProjector.project(
                history.mapNotNull { point ->
                    runCatching {
                        com.deniz0706.ykstakip.util.RankTrendPoint(
                            java.time.LocalDate.parse(point.date), point.rank
                        )
                    }.getOrNull()
                },
                targetDate
            )
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth().clayEnter()
            .clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 9.dp),
        shape = RoundedCornerShape(YksTokens.Shape.panel),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Column(
            modifier = Modifier.padding(YksTokens.Space.cardContent),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Sıralama Motoru", style = MaterialTheme.typography.titleLarge, color = c.onSurface)
            Text(
                "OBP hedef değil; yerleştirme puanına eklenen girdidir. Tahminler 2026 sıralama dağılımıyla hesaplanır.",
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Önceki yıl bir programa yerleştim", style = MaterialTheme.typography.bodyMedium, color = c.onSurface)
                    Text(
                        "Açıksa OBP katkısı yarım katsayıyla hesaplanır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant
                    )
                }
                Switch(
                    checked = previouslyPlaced,
                    onCheckedChange = onPreviouslyPlacedChange
                )
            }
            Text("Puan türü", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "TYT" to "TYT",
                    "SAY" to "Sayısal",
                    "EA" to "Eşit Ağırlık",
                    "SÖZ" to "Sözel",
                    "DİL" to "Dil"
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = {
                            if (selectedMode != mode) {
                                selectedMode = mode
                                backupRepository.setSelectedMode(mode)
                            }
                        },
                        label = { Text(label) }
                    )
                }
            }
            androidx.compose.material3.HorizontalDivider(color = c.outlineVariant.copy(alpha = 0.45f))
            Text("Hedeflerin", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            Text("Hedef bölüm simülasyonu", style = MaterialTheme.typography.titleSmall, color = c.onSurface)
            TextButton(
                onClick = { showYokAtlasPicker = true },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (targetDepartment.isBlank()) "YÖK Atlas'tan bölüm / üniversite seç" else "Hedef: $targetDepartment · Değiştir") }
            Text(
                text = if (targetDepartment.isBlank()) {
                    "Simülasyon için önce YÖK Atlas'tan üniversite ve bölüm seç."
                } else {
                    "YÖK Atlas taban başarı sırası: ${targetRank?.let { java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr", "TR")).format(it) } ?: "bulunamadı"}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (targetDepartment.isBlank() || targetRank == null) c.onSurfaceVariant else c.primary
            )
            if (targetRank != null && currentEstimate != null) {
                if (targetDepartment.isNotBlank()) {
                    Text("Hedef: $targetDepartment", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                }
                Text(
                    text = if (simulatedExtraNets == null) {
                        "Son deneme dağılımına göre 80 adımlık simülasyonda hedefe ulaşılamadı."
                    } else if (simulatedExtraNets == 0) {
                        "Mevcut tahminin hedef sıralama içinde."
                    } else {
                        "Model, mevcut denemendeki boş soru kapasitesini kullanarak $simulatedExtraNets ek doğru (+$simulatedExtraNets net) varsayıyor. Bu garanti veya çalışma planı değil; yalnızca matematiksel senaryo."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.primary
                )
                simulatedPlan?.take(5)?.forEachIndexed { index, step ->
                    Text(
                        "${index + 1}. ${step.examLabel} · ${step.subject}: +1 net varsayımı → sıra ${java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr", "TR")).format(step.rankBefore)} → ${java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr", "TR")).format(step.rankAfter)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant
                    )
                }
                if ((simulatedPlan?.size ?: 0) > 5) {
                    Text("Diğer ${simulatedPlan!!.size - 5} adım, aynı sıralama etkisi hesabıyla devam ediyor.",
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
            } else if (targetRank != null && selectedMode !in setOf("TYT", "SAY")) {
                Text("YÖK Atlas hedef sırası kaydedildi. Bu puan türü için sıralama tahmini henüz desteklenmediğinden fark hesabı gösterilmiyor.",
                    style = MaterialTheme.typography.bodySmall, color = c.tertiary)
            } else {
                Text("YÖK Atlas'tan bir program seçtiğinde hedef sırası otomatik gelir; mevcut tahmininle farkı hesaplarız.",
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            androidx.compose.material3.HorizontalDivider(color = c.outlineVariant.copy(alpha = 0.45f))
            Text("Yedek hedefler", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            Text("En fazla 3 alternatif programı karşılaştırma için sakla.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            TextButton(
                enabled = backupTargets.size < com.deniz0706.ykstakip.data.BackupTargetRepository.MAX_TARGETS,
                onClick = { showBackupYokAtlasPicker = true },
                modifier = Modifier.fillMaxWidth()
            ) { Text("YÖK Atlas'tan yedek hedef seç · $selectedMode") }
            if (backupTargets.size >= com.deniz0706.ykstakip.data.BackupTargetRepository.MAX_TARGETS) {
                Text("En fazla 3 yedek hedef kaydedebilirsin.", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            }
            backupTargets.forEach { target ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(target.name, style = MaterialTheme.typography.bodyMedium,
                            color = c.onSurface, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${target.mode} · hedef sıra %s".format(
                                java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr", "TR")).format(target.targetRank)
                            ),
                            style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant
                        )
                        val gap = backupGaps[target.id]
                        Text(
                            when {
                                target.mode !in setOf("TYT", "SAY") ->
                                    "Bu puan türü için hedef kaydedildi; sıralama simülasyonu henüz desteklenmiyor."
                                (if (target.mode == "TYT") tytEstimate else sayEstimate) == null ->
                                    "Bu hedef türü için gerekli deneme verisi eksik."
                                gap == 0 -> "Bu hedef aralığındasın."
                                gap != null -> "Yaklaşık $gap ek doğru cevap gerekiyor."
                                else -> "80 ek doğru cevaplık simülasyon sınırında hedefe ulaşılamadı."
                            },
                            style = MaterialTheme.typography.bodySmall, color = c.primary
                        )
                    }
                    TextButton(onClick = {
                        backupRepository.delete(target.id)
                        backupTargets = backupRepository.getAll()
                    }) { Text("Sil") }
                }
            }
            if (oneNetImpacts.isNotEmpty()) {
                androidx.compose.material3.HorizontalDivider(color = c.outlineVariant.copy(alpha = 0.45f))
                Text("Çalışma öncelikleri", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
                Text("Bir doğru cevabın tahmini sıralamaya etkisi · mevcut deneme dağılımına göre", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                oneNetImpacts.take(5).forEachIndexed { index, impact ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${index + 1}. ${impact.first}", style = MaterialTheme.typography.bodyMedium, color = c.onSurface)
                        Text(
                            if (impact.second > 0) "≈ ${java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr", "TR")).format(impact.second)} sıra" else "ölçülemeyen etki",
                            style = MaterialTheme.typography.labelMedium, color = c.primary
                        )
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider(color = c.outlineVariant.copy(alpha = 0.45f))
            Text("Sıralama analizi", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            Text(
                obp?.let { "Hesaplamada kullanılan OBP: ${Fmt.net(it)}" } ?: "OBP girilmedi · sıralama tahmini kapalı",
                style = MaterialTheme.typography.labelMedium,
                color = if (obp == null) c.error else c.primary
            )
            if (showYokAtlasPicker) {
                YokAtlasProgramPickerDialog(
                    scoreType = selectedMode,
                    onDismiss = { showYokAtlasPicker = false },
                    onSelected = { program ->
                        targetDepartment = program.displayName
                        targetRankText = program.baseRank?.toString().orEmpty()
                        backupRepository.savePrimaryTarget(
                            com.deniz0706.ykstakip.data.SavedRankingTarget(
                                name = program.displayName,
                                targetRank = program.baseRank,
                                mode = selectedMode
                            )
                        )
                        showYokAtlasPicker = false
                    }
                )
            }
            if (showBackupYokAtlasPicker) {
                YokAtlasProgramPickerDialog(
                    scoreType = selectedMode,
                    onDismiss = { showBackupYokAtlasPicker = false },
                    onSelected = { program ->
                        val rank = program.baseRank
                        if (rank != null && rank > 0) {
                            backupRepository.save(
                                com.deniz0706.ykstakip.data.BackupTarget(
                                    id = System.currentTimeMillis(),
                                    name = program.displayName,
                                    targetRank = rank,
                                    mode = selectedMode
                                )
                            )
                            backupTargets = backupRepository.getAll()
                        } else {
                            android.widget.Toast.makeText(
                                backupContext,
                                "Bu program için YÖK Atlas'ta kullanılabilir taban sırası yok.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                        showBackupYokAtlasPicker = false
                    }
                )
            }
            if (selectedMode in setOf("EA", "SÖZ", "DİL")) {
                Text(
                    if (selectedMode == "DİL")
                        "Dil programları YÖK Atlas'tan seçilebilir. YDT deneme kaydı olmadığı için sıralama simülasyonu henüz hesaplanmıyor."
                    else
                        "Bu puan türü için YÖK Atlas hedefi kaydedilebilir; mevcut sıralama motoru yalnızca TYT ve Sayısal için kalibre edildiğinden tahmin gösterilmiyor.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.tertiary
                )
            }
            if (obp == null || obp !in 0.0..100.0) {
                Text("Sıralama tahmini için Ayarlar bölümüne geçip OBP değerini gir.", color = c.error,
                    style = MaterialTheme.typography.bodyMedium)
            } else if (currentEstimate == null) {
                Text(
                    when (selectedMode) {
                        "TYT" -> "TYT denemesi eklediğinde tahmini sıralaman burada görünecek."
                        "SAY" -> "Sayısal sıralama için hem TYT hem Sayısal AYT denemesi gerekli."
                        "EA" -> "Eşit Ağırlık sıralama tahmini henüz kalibre edilmedi."
                        "SÖZ" -> "Sözel sıralama tahmini henüz kalibre edilmedi."
                        else -> "Dil sıralaması için YDT deneme kaydı ve ayrı bir tahmin modeli gerekli."
                    },
                    color = c.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (selectedMode == "TYT") "Tahmini TYT sırası" else "Tahmini Sayısal sırası",
                        style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
                    Text("%,d".format(java.util.Locale("tr", "TR"), currentEstimate.center),
                        style = MaterialTheme.typography.displaySmall, color = c.primary, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "Olası aralık: %s – %s".format(
                            java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr", "TR")).format(currentEstimate.lower),
                            java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr", "TR")).format(currentEstimate.upper)
                        ),
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant
                    )
                    if (projectedRank != null) {
                        val numberFormat = java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr", "TR"))
                        Text(
                            "YKS günü sıra tahmini: ~${numberFormat.format(projectedRank.center)}",
                            style = MaterialTheme.typography.bodySmall, color = c.secondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Eğilim aralığı: ${numberFormat.format(projectedRank.lower)} – ${numberFormat.format(projectedRank.upper)} · son 5 deneme",
                            style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant
                        )
                    } else if (configuredExamDate != null) {
                        Text("Sıralama projeksiyonu için en az 3 tarihli deneme gerekli.",
                            style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    }
                }
                if (chartPoints.isNotEmpty()) {
                    Text("Sıralama gelişimi · dokunarak denemeyi seç",
                        style = MaterialTheme.typography.labelLarge, color = c.onSurface)
                    val safeIndex = selectedIndex.coerceIn(0, chartPoints.lastIndex)
                    val point = chartPoints[safeIndex]
                    Text("${point.date} · ${point.title}: %s".format(
                        java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr", "TR")).format(point.rank)
                    ), style = MaterialTheme.typography.labelMedium, color = c.primary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        androidx.compose.material3.TextButton(
                            enabled = safeIndex > 0, onClick = { selectedIndex = safeIndex - 1 }
                        ) { Text("Önceki") }
                        Text("${safeIndex + 1} / ${chartPoints.size}", Modifier.align(Alignment.CenterVertically))
                        androidx.compose.material3.TextButton(
                            enabled = safeIndex < chartPoints.lastIndex, onClick = { selectedIndex = safeIndex + 1 }
                        ) { Text("Sonraki") }
                    }
                    androidx.compose.foundation.Canvas(
                        Modifier.fillMaxWidth().height(124.dp)
                            .pointerInput(chartPoints, selectedMode) {
                                detectTapGestures { tap ->
                                    if (chartPoints.size > 1) {
                                        selectedIndex = nearestRankIndex(
                                            tap.x, size.width.toFloat(), 12.dp.toPx(), chartPoints.size
                                        )
                                    }
                                }
                            }
                    ) {
                        val values = chartPoints.map { it.rank.toFloat() }
                        val best = values.minOrNull() ?: 1f
                        val worst = values.maxOrNull() ?: best + 1f
                        val range = (worst - best).coerceAtLeast(1f)
                        val inset = 12.dp.toPx()
                        val chartWidth = size.width - inset * 2
                        val chartHeight = size.height - inset * 2
                        val points = values.mapIndexed { index, value ->
                            androidx.compose.ui.geometry.Offset(
                                inset + chartWidth * index / (values.lastIndex).coerceAtLeast(1),
                                inset + chartHeight * ((value - best) / range)
                            )
                        }
                        repeat(3) { index ->
                            val y = inset + chartHeight * index / 2f
                            drawLine(c.outlineVariant.copy(alpha = 0.55f),
                                androidx.compose.ui.geometry.Offset(inset, y),
                                androidx.compose.ui.geometry.Offset(size.width - inset, y), 1.dp.toPx())
                        }
                        if (points.size > 1) {
                            val path = androidx.compose.ui.graphics.Path().apply {
                                moveTo(points.first().x, points.first().y)
                                points.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(path, c.primary.copy(alpha = 0.18f),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(11.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                            drawPath(path, c.primary,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                        }
                        points.forEachIndexed { index, p ->
                            drawCircle(if (index == safeIndex) c.tertiary else c.primary,
                                radius = if (index == safeIndex) 6.dp.toPx() else 3.5.dp.toPx(), center = p)
                        }
                    }
                    Text("Grafikte yukarı yön daha iyi sıralamayı gösterir.",
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
            }
        }
    }
}


/** Adapts the newer UI exam model to the original calibrated ranking engine contract. */
private fun Exam.toRankingEngineExam(): com.deniz0706.ykstakip.domain.Exam =
    com.deniz0706.ykstakip.domain.Exam(
        id = id,
        title = title,
        date = date,
        type = com.deniz0706.ykstakip.domain.ExamType.valueOf(type.name),
        aytField = aytField?.let { com.deniz0706.ykstakip.domain.AytField.valueOf(it.name) },
        subjects = subjects.map { subject ->
            com.deniz0706.ykstakip.domain.SubjectResult(
                subject = subject.subject,
                questionCount = subject.questionCount,
                correct = subject.correct,
                wrong = subject.wrong,
                timeMinutes = subject.timeMinutes,
                weakTopics = subject.weakTopics
            )
        },
        notes = notes,
        publisher = publisher
    )


@Composable
private fun YokAtlasProgramPickerDialog(
    scoreType: String,
    onDismiss: () -> Unit,
    onSelected: (YokAtlasProgramResult) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repository = remember(context) { YokAtlasRepository(context) }
    var query by remember { mutableStateOf("") }
    var groups by remember(scoreType) { mutableStateOf<List<YokAtlasProgramGroup>>(emptyList()) }
    var selectedGroup by remember { mutableStateOf<YokAtlasProgramGroup?>(null) }
    var programs by remember { mutableStateOf<List<YokAtlasProgramResult>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(scoreType, reloadToken) {
        loading = true
        error = null
        runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.searchProgramGroups(scoreType) } }
            .onSuccess { groups = it; loading = false }
            .onFailure { error = it.message ?: "YÖK Atlas verileri alınamadı."; loading = false }
    }
    LaunchedEffect(selectedGroup, reloadToken) {
        val group = selectedGroup ?: return@LaunchedEffect
        loading = true
        error = null
        runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.searchPrograms(group.id, scoreType) } }
            .onSuccess { programs = it; loading = false }
            .onFailure { error = it.message ?: "Programlar alınamadı."; loading = false }
    }

    val normalizedQuery = query.trim().lowercase(java.util.Locale("tr", "TR"))
    val visibleGroups = groups.filter { normalizedQuery.isBlank() || it.name.lowercase(java.util.Locale("tr", "TR")).contains(normalizedQuery) }
    val visiblePrograms = programs.filter {
        normalizedQuery.isBlank() ||
            it.university.lowercase(java.util.Locale("tr", "TR")).contains(normalizedQuery) ||
            it.program.lowercase(java.util.Locale("tr", "TR")).contains(normalizedQuery) ||
            it.city.lowercase(java.util.Locale("tr", "TR")).contains(normalizedQuery)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("YÖK Atlas · $scoreType")
                if (selectedGroup != null) {
                    TextButton(onClick = { selectedGroup = null; programs = emptyList(); query = "" }) {
                        Text("← Bölüm listesine dön")
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(if (selectedGroup == null) "Bölüm ara" else "Üniversite / şehir filtrele") }
                )
                when {
                    loading -> CircularProgressIndicator()
                    error != null -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(error!!, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = {
                            repository.clearCache()
                            error = null
                            reloadToken++
                        }) { Text("Yeniden dene · güncel veriyi çek") }
                    }
                    selectedGroup == null && visibleGroups.isEmpty() ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Bu puan türünde bölüm bulunamadı.")
                            TextButton(onClick = {
                                repository.clearCache()
                                reloadToken++
                            }) { Text("Yeniden dene") }
                        }
                    selectedGroup == null -> LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(visibleGroups, key = { it.id }) { group ->
                            TextButton(
                                onClick = { selectedGroup = group; query = "" },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(group.name, modifier = Modifier.fillMaxWidth()) }
                        }
                    }
                    visiblePrograms.isEmpty() ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(if (query.isBlank()) "Bu bölüm için program kaydı bulunamadı."
                                else "Aramana uygun program bulunamadı.")
                            if (query.isBlank()) {
                                TextButton(onClick = {
                                    repository.clearCache()
                                    reloadToken++
                                }) { Text("Yeniden dene · güncel veriyi çek") }
                            }
                        }
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(visiblePrograms, key = { it.guideCode }) { program ->
                            TextButton(
                                onClick = { onSelected(program) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(program.displayName, fontWeight = FontWeight.SemiBold)
                                    Text(program.detail, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } }
    )
}
