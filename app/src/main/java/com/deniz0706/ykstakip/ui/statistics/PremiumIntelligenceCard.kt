package com.deniz0706.ykstakip.ui.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.ui.theme.YksTokens
import com.deniz0706.ykstakip.ui.theme.clayRaised
import com.deniz0706.ykstakip.util.PerformanceIntelligence

private enum class ExamMetric(val label: String, val shortLabel: String) {
    CORRECT("Doğru", "doğru"),
    WRONG("Yanlış", "yanlış"),
    NET("Net", "net"),
    TIME("Dk / soru", "dk/soru")
}

@Composable
internal fun PremiumIntelligenceCard(
    exams: List<Exam>,
    window: Int = 5
) {
    val fullExams = remember(exams) { exams.filterNot { it.isBranchExam } }
    var selectedType by remember { mutableStateOf(ExamType.TYT) }
    val availableAytFields = remember(exams) {
        exams.filter { it.type == ExamType.AYT }.mapNotNull { it.aytField }.distinct()
    }
    var selectedAytField by remember(availableAytFields) {
        mutableStateOf(availableAytFields.firstOrNull())
    }
    val aytField = if (selectedType == ExamType.AYT) selectedAytField else null
    val filtered = remember(fullExams, selectedType, aytField, window) {
        fullExams.filter { it.type == selectedType && (selectedType != ExamType.AYT || aytField == null || it.aytField == aytField) }
            .sortedBy { it.date }.takeLast(window)
    }
    val subjectExams = remember(exams, selectedType, aytField, window) {
        exams.filter { it.type == selectedType && (selectedType != ExamType.AYT || aytField == null || it.aytField == aytField) }
            .sortedBy { it.date }.takeLast(window)
    }
    val report = remember(exams, selectedType, aytField, window) {
        PerformanceIntelligence.analyze(exams, selectedType, aytField, window = window)
    }
    var selectedSubject by remember(selectedType, aytField) { mutableStateOf<String?>(null) }
    val availableSubjects = remember(report.subjects) { report.subjects.map { it.subject } }
    val activeSubject = selectedSubject?.takeIf { it in availableSubjects }
    val activeSubjectStats = report.subjects.firstOrNull { it.subject == activeSubject }
    val c = MaterialTheme.colorScheme

    Card(
        modifier = Modifier.fillMaxWidth().clayRaised(
            shape = RoundedCornerShape(YksTokens.Shape.panel),
            depth = 8.dp,
            tint = c.surfaceContainerLow
        ),
        shape = RoundedCornerShape(YksTokens.Shape.panel),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (selectedType == ExamType.TYT) "Branş İstatistikleri · TYT"
                    else "Branş İstatistikleri · AYT ${aytField?.label ?: "Tüm alanlar"}",
                style = MaterialTheme.typography.titleMedium,
                color = c.onSurface
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                ExamType.values().forEach { option ->
                    FilterChip(
                        selected = selectedType == option,
                        onClick = { selectedType = option },
                        label = { Text(option.label) }
                    )
                }
            }
            if (selectedType == ExamType.AYT && availableAytFields.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableAytFields.forEach { field ->
                        FilterChip(
                            selected = selectedAytField == field,
                            onClick = { selectedAytField = field; selectedSubject = null },
                            label = { Text(field.label) }
                        )
                    }
                }
            }

            if (report.examCount == 0 || (filtered.isEmpty() && subjectExams.isEmpty())) {
                Text("Bu kategoride henüz deneme kaydı yok.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(if (window == Int.MAX_VALUE) "Tüm denemelerin ortalaması" else "Seçili dönem ortalaması",
                            style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                        Text(report.recentAverage?.let { String.format(java.util.Locale("tr", "TR"), "%.2f net", it) } ?: "—",
                            style = MaterialTheme.typography.titleLarge, color = c.primary)
                    }
                    Column {
                        Text("Önceki döneme fark", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                        Text(report.change?.let { String.format(java.util.Locale("tr", "TR"), "%+.2f net", it) } ?: "—",
                            style = MaterialTheme.typography.titleMedium,
                            color = when { report.change == null -> c.onSurfaceVariant; report.change >= 0.0 -> c.primary; else -> c.error })
                    }
                }

                Text("Branş seç", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = activeSubject == null,
                        onClick = { selectedSubject = null },
                        label = { Text("Genel") }
                    )
                    availableSubjects.forEach { subject ->
                        FilterChip(
                            selected = activeSubject == subject,
                            onClick = { selectedSubject = subject },
                            label = { Text(subject) }
                        )
                    }
                }

                if (activeSubjectStats != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${activeSubjectStats.sampleCount} deneme", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                        Text(
                            "${String.format(java.util.Locale("tr", "TR"), "%.2f", activeSubjectStats.recentAverage)} net ort.",
                            style = MaterialTheme.typography.labelMedium, color = c.primary
                        )
                    }
                    Text(
                        "Son deneme: ${String.format(java.util.Locale("tr", "TR"), "%.2f", activeSubjectStats.latestNet)} net · doğru oranı %${(activeSubjectStats.averageAccuracy * 100).toInt()}",
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant
                    )
                }
                MetricHistoryChart(
                    title = activeSubject ?: "Deneme Geneli",
                    exams = if (activeSubject == null) filtered else subjectExams.filter { it.subject(activeSubject) != null },
                    subjectName = activeSubject
                )

                Text("SONUÇLARA GÖRE ÇALIŞMA ÖNERİLERİ",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.secondary)
                val actionSubjects = report.subjects
                    .sortedWith(compareBy<PerformanceIntelligence.SubjectTrend> { it.averageAccuracy }
                        .thenBy { it.change ?: 0.0 })
                    .take(3)
                if (actionSubjects.isEmpty()) {
                    Text("Branş bazında öneri oluşturmak için deneme verisi gerekli.",
                        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                } else {
                    actionSubjects.forEach { subjectTrend ->
                        val latestResult = subjectExams.lastOrNull { it.subject(subjectTrend.subject) != null }?.subject(subjectTrend.subject)
                        val blankCount = latestResult?.let {
                            (it.questionCount - it.correct - it.wrong).coerceAtLeast(0)
                        } ?: 0
                        val topics = subjectTrend.weakTopics.take(2)
                        val action = when {
                            topics.isNotEmpty() ->
                                "Bugünkü oturum: ${topics.joinToString(" ve ")} konusundan 12 temel-orta soru çöz. Yanlış ve boşları hata türüyle kaydet; sonraki gün aynı konudan 8 soru tekrar et."
                            latestResult != null && blankCount > latestResult.wrong ->
                                "Son denemede $blankCount boş, ${latestResult.wrong} yanlış var. Önce boş bıraktığın soruların çözümlerini öğren; ardından aynı kazanımdan 12 benzer soru çöz."
                            subjectTrend.averageAccuracy < 0.60 ->
                                "Son dönem doğru oranı %${(subjectTrend.averageAccuracy * 100).toInt()}. 10 temel, 10 orta seviye soru çöz; her yanlışın nedenini bir cümleyle not et."
                            subjectTrend.change != null && subjectTrend.change < -1.0 ->
                                "Önceki döneme göre ${String.format(java.util.Locale("tr", "TR"), "%.1f", subjectTrend.change)} net gerileme var. 15 soruluk süreli mini set çöz, ardından 15 dakika yanlış analizi yap."
                            else ->
                                "Son dönem ortalaman ${String.format(java.util.Locale("tr", "TR"), "%.1f", subjectTrend.recentAverage)} net. 20 karma soru çöz; yanlış ve boşları konu başlığıyla etiketle."
                        }
                        Column(
                            Modifier.fillMaxWidth()
                                .clickable { selectedSubject = subjectTrend.subject }
                                .padding(vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(subjectTrend.subject, style = MaterialTheme.typography.titleSmall,
                                    color = c.onSurface)
                                Text("${String.format(java.util.Locale("tr", "TR"), "%.1f", subjectTrend.recentAverage)} net ort.",
                                    style = MaterialTheme.typography.labelMedium, color = c.primary)
                            }
                            SelectionContainer {
                                Text(action, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                            }
                            Text("Grafikte bu branşı açmak için dokun",
                                style = MaterialTheme.typography.labelSmall, color = c.secondary)
                        }
                    }
                }
                if (report.insufficientData) {
                    Text("Kayıt sayısı az; eğilimler kesin sonuç olarak yorumlanmamalı.",
                        style = MaterialTheme.typography.labelSmall, color = c.tertiary)
                }
            }
        }
    }
}

@Composable
private fun MetricHistoryChart(title: String, exams: List<Exam>, subjectName: String?) {
    val c = MaterialTheme.colorScheme
    var metric by remember(title) { mutableStateOf(ExamMetric.NET) }
    var selectedIndex by remember(title) { mutableIntStateOf(exams.lastIndex.coerceAtLeast(0)) }
    val points = remember(exams, subjectName, metric) {
        exams.mapNotNull { exam ->
            val subject = subjectName?.let(exam::subject)
            val value = when (metric) {
                ExamMetric.CORRECT -> (subject?.correct ?: if (subjectName == null) exam.totalCorrect else return@mapNotNull null).toDouble()
                ExamMetric.WRONG -> (subject?.wrong ?: if (subjectName == null) exam.totalWrong else return@mapNotNull null).toDouble()
                ExamMetric.NET -> (subject?.net ?: if (subjectName == null) exam.totalNet else return@mapNotNull null)
                ExamMetric.TIME -> {
                    val count = subject?.questionCount ?: if (subjectName == null) exam.totalQuestions else 0
                    val minutes = subject?.timeMinutes ?: if (subjectName == null) exam.totalTimeMinutes else 0
                    if (count > 0 && minutes > 0) minutes.toDouble() / count else null
                }
            }
            value?.let { exam to it }
        }
    }
    val safeIndex = selectedIndex.coerceIn(0, (points.size - 1).coerceAtLeast(0))
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ExamMetric.values().forEach { option ->
                FilterChip(
                    selected = metric == option,
                    onClick = { metric = option; selectedIndex = (points.size - 1).coerceAtLeast(0) },
                    label = { Text(option.label) }
                )
            }
        }
        if (points.isEmpty()) {
            Text(if (metric == ExamMetric.TIME) "Süre bilgisi girilmiş deneme yok." else "Bu branşta henüz veri yok.",
                style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        } else {
            val selected = points[safeIndex]
            val shown = if (metric == ExamMetric.TIME) String.format(java.util.Locale("tr", "TR"), "%.2f dk/soru", selected.second)
                else String.format(java.util.Locale("tr", "TR"), "%.2f", selected.second)
            Text("${selected.first.date} · ${selected.first.title}: $shown",
                style = MaterialTheme.typography.labelMedium, color = c.primary)
            Canvas(
                Modifier.fillMaxWidth().height(82.dp).pointerInput(points, metric) {
                    detectTapGestures { tap ->
                        if (points.size > 1) {
                            val index = ((tap.x / size.width) * (points.size - 1)).toInt().coerceIn(0, points.lastIndex)
                            selectedIndex = index
                        }
                    }
                }
            ) {
                val values = points.map { it.second.toFloat() }
                val min = values.minOrNull() ?: 0f
                val max = values.maxOrNull() ?: 1f
                val range = (max - min).coerceAtLeast(1f)
                val inset = 10.dp.toPx()
                val width = size.width - inset * 2
                val height = size.height - inset * 2
                val coords = values.mapIndexed { index, value ->
                    Offset(inset + width * index / (values.lastIndex).coerceAtLeast(1),
                        inset + height * (1f - (value - min) / range))
                }
                val path = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    coords.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(path, c.primary.copy(alpha = 0.22f), style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round))
                drawPath(path, c.primary, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                coords.forEachIndexed { index, point ->
                    drawCircle(if (index == safeIndex) c.tertiary else c.primary, radius = if (index == safeIndex) 6.dp.toPx() else 3.5.dp.toPx(), center = point)
                }
            }
            Text("Grafikteki noktaya dokunarak denemeyi seç.",
                style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
    }
}
