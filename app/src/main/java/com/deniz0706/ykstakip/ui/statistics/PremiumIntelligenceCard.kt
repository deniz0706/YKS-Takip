package com.deniz0706.ykstakip.ui.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.ui.theme.YksTokens
import com.deniz0706.ykstakip.ui.theme.clayRaised
import com.deniz0706.ykstakip.util.PerformanceIntelligence

@Composable
internal fun PremiumIntelligenceCard(
    exams: List<Exam>,
    type: ExamType,
    aytField: AytField? = null,
    window: Int = 5
) {
    val report = remember(exams, type, aytField, window) {
        PerformanceIntelligence.analyze(exams, type, aytField, window = window)
    }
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (type == ExamType.TYT) "TYT branş istatistikleri"
                    else "AYT branş istatistikleri · ${aytField?.name ?: "Tüm alanlar"}",
                style = MaterialTheme.typography.titleMedium,
                color = c.onSurface
            )

            if (report.examCount == 0) {
                Text(
                    text = "Bu kategoride henüz deneme kaydı yok.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(if (window == Int.MAX_VALUE) "Tüm denemelerin ortalaması" else "Seçili dönem ortalaması", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                        Text(
                            report.recentAverage?.let { String.format(java.util.Locale("tr", "TR"), "%.2f net", it) } ?: "—",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.primary
                        )
                    }
                    Column {
                        Text("Önceki döneme fark", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                        Text(
                            report.change?.let { String.format(java.util.Locale("tr", "TR"), "%+.2f net", it) } ?: "Yetersiz veri",
                            style = MaterialTheme.typography.titleMedium,
                            color = when {
                                report.change == null -> c.onSurfaceVariant
                                report.change >= 0.0 -> c.primary
                                else -> c.error
                            }
                        )
                    }
                }

                report.consistency?.let {
                    Text(
                        text = "Son dönem değişkenliği: ${String.format(java.util.Locale("tr", "TR"), "%.2f", it)} net (düşük olması daha istikrarlı).",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant
                    )
                }

                report.subjects.forEach { subject ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(subject.subject, style = MaterialTheme.typography.bodyMedium, color = c.onSurface)
                            Text(
                                String.format(
                                    java.util.Locale("tr", "TR"),
                                    "%.2f net · son %.2f · %d%% doğru · %d kayıt%s",
                                    subject.recentAverage,
                                    subject.latestNet,
                                    (subject.averageAccuracy * 100).toInt(),
                                    subject.sampleCount,
                                    subject.change?.let { " · ${if (it >= 0) "+" else ""}${String.format(java.util.Locale("tr", "TR"), "%.2f", it)}" } ?: ""
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = c.onSurfaceVariant
                            )
                        }
                        if (subject.weakTopics.isNotEmpty()) {
                            Text(
                                text = "Tekrar etiketleri: ${subject.weakTopics.joinToString()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.onSurfaceVariant
                            )
                        }
                    }
                }

                if (report.insufficientData) {
                    Text(
                        text = "Kayıt sayısı az; eğilimler kesin sonuç olarak yorumlanmamalı.",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.tertiary
                    )
                }
            }
        }
    }
}
