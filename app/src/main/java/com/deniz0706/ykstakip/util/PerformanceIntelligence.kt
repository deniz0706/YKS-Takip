package com.deniz0706.ykstakip.util

import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.SubjectConfigs
import kotlin.math.sqrt

/** Deterministic, evidence-bounded analysis of recorded exam results. */
object PerformanceIntelligence {
    data class SubjectTrend(
        val subject: String,
        val recentAverage: Double,
        val previousAverage: Double?,
        val change: Double?,
        val latestNet: Double,
        val averageAccuracy: Double,
        val averageMinutesPerQuestion: Double?,
        val volatility: Double,
        val weakTopics: List<String>,
        val sampleCount: Int
    )

    data class Report(
        val examCount: Int,
        val recentAverage: Double?,
        val previousAverage: Double?,
        val change: Double?,
        val consistency: Double?,
        val subjects: List<SubjectTrend>,
        val insufficientData: Boolean
    )

    fun analyze(
        exams: List<Exam>,
        type: ExamType,
        aytField: AytField? = null,
        window: Int = 5
    ): Report {
        require(window >= 1)
        val matching = exams.filter {
            it.type == type && (type != ExamType.AYT || aytField == null || it.aytField == aytField)
        }.sortedBy { it.date }

        // Overall TYT/AYT scores must remain based on full mocks only.
        val fullMocks = matching.filterNot { it.isBranchExam }
        val recentFull = fullMocks.takeLast(window)
        val previousFull = fullMocks.dropLast(window).takeLast(window)
        val recentAverage = recentFull.takeIf { it.isNotEmpty() }?.map { it.totalNet }?.average()
        val previousAverage = previousFull.takeIf { it.isNotEmpty() }?.map { it.totalNet }?.average()
        val fullNets = recentFull.map { it.totalNet }
        val consistency = if (fullNets.size >= 2) {
            val mean = fullNets.average()
            sqrt(fullNets.map { (it - mean) * (it - mean) }.average())
        } else null

        // Subject trends combine full-mock breakdowns and branch exams. Canonical
        // catalog IDs merge the same lesson across TYT/AYT and different exam modes.
        val subjectRows = matching.flatMap { exam ->
            exam.subjects.map { subject -> Triple(exam.date, subject, exam.isBranchExam) }
        }
        val grouped = subjectRows.groupBy { SubjectConfigs.canonicalId(it.second.subject) }
        val trends = grouped.values.mapNotNull { group ->
            val rows = group.sortedBy { it.first }
            if (rows.isEmpty()) return@mapNotNull null
            val recent = rows.takeLast(window)
            val previous = rows.dropLast(window).takeLast(window)
            val values = recent.map { it.second.net }
            val average = values.average()
            val accuracy = recent.mapNotNull { (_, result, _) ->
                if (result.questionCount <= 0) null
                else (result.correct.toDouble() / result.questionCount).coerceIn(0.0, 1.0)
            }
            val times = recent.mapNotNull { it.second.minutesPerQuestion?.takeIf { value -> value > 0.0 } }
            val topics = recent.flatMap { it.second.weakTopics }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .groupingBy { it }.eachCount()
                .entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(3)
                .map { it.key }
            val deviation = if (values.size >= 2) {
                sqrt(values.map { (it - average) * (it - average) }.average())
            } else 0.0
            val previousAverage = previous.takeIf { it.isNotEmpty() }?.map { it.second.net }?.average()
            SubjectTrend(
                subject = rows.last().second.subject,
                recentAverage = average,
                previousAverage = previousAverage,
                change = previousAverage?.let { average - it },
                latestNet = rows.last().second.net,
                averageAccuracy = accuracy.takeIf { it.isNotEmpty() }?.average() ?: 0.0,
                averageMinutesPerQuestion = times.takeIf { it.isNotEmpty() }?.average(),
                volatility = deviation,
                weakTopics = topics,
                sampleCount = rows.size
            )
        }.sortedWith(compareBy<SubjectTrend> { it.averageAccuracy }.thenBy { it.recentAverage })

        return Report(
            examCount = matching.size,
            recentAverage = recentAverage,
            previousAverage = previousAverage,
            change = if (recentAverage != null && previousAverage != null) recentAverage - previousAverage else null,
            consistency = consistency,
            subjects = trends,
            insufficientData = matching.size < 3
        )
    }

    fun toCoachSummary(report: Report, label: String): String {
        if (report.examCount == 0) return "$label: Henüz analiz edilecek deneme kaydı yok."
        val lines = mutableListOf("$label performans analizi: ${report.examCount} deneme.")
        report.recentAverage?.let {
            lines += "Son dönem genel deneme ortalaması: ${"%.2f".format(java.util.Locale("tr", "TR"), it)} net."
        }
        if (report.change != null) {
            val direction = when {
                report.change > 0.05 -> "artış"
                report.change < -0.05 -> "düşüş"
                else -> "yatay"
            }
            lines += "Önceki dönem genel deneme farkı: ${"%+.2f".format(java.util.Locale("tr", "TR"), report.change)} net ($direction)."
        } else {
            lines += "Genel deneme karşılaştırması için yeterli geçmiş henüz yok."
        }
        report.consistency?.let {
            lines += "Son dönem genel deneme net standart sapması: ${"%.2f".format(java.util.Locale("tr", "TR"), it)}."
        }
        report.subjects.take(5).forEach { subject ->
            val change = subject.change?.let {
                " / dönem farkı ${"%+.2f".format(java.util.Locale("tr", "TR"), it)}"
            }.orEmpty()
            val topics = subject.weakTopics.takeIf { it.isNotEmpty() }?.joinToString() ?: "etiketlenmiş konu yok"
            lines += "${subject.subject}: son ort. ${"%.2f".format(java.util.Locale("tr", "TR"), subject.recentAverage)} net$change; doğru oranı ${(subject.averageAccuracy * 100).toInt()}%; örnek sayısı ${subject.sampleCount}; tekrar etiketleri: $topics."
        }
        if (report.insufficientData) lines += "Kayıt sayısı az; bu sonuçları kesin eğilim olarak sunma."
        lines += "Branş sonuçları ders bazlı analizde kullanılır; genel TYT/AYT ortalamasını etkilemez."
        return lines.joinToString("\n")
    }
}
