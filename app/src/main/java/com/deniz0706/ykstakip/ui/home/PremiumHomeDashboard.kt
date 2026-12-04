package com.deniz0706.ykstakip.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.StudyDay
import com.deniz0706.ykstakip.ui.components.ClayDualRing
import com.deniz0706.ykstakip.ui.components.DashboardMetric
import com.deniz0706.ykstakip.ui.components.DashboardPanel
import com.deniz0706.ykstakip.ui.components.DashboardRing
import com.deniz0706.ykstakip.ui.components.NetTrendChart
import com.deniz0706.ykstakip.ui.theme.YksTokens
import com.deniz0706.ykstakip.ui.theme.clayCanvas
import com.deniz0706.ykstakip.ui.theme.clayEnter
import com.deniz0706.ykstakip.ui.theme.clayFloat
import com.deniz0706.ykstakip.ui.theme.clayInset
import com.deniz0706.ykstakip.ui.theme.clayRaised
import com.deniz0706.ykstakip.ui.theme.squishy
import com.deniz0706.ykstakip.util.Fmt
import com.deniz0706.ykstakip.util.XpRules

private val GainColor = Color(0xFF3DDC97)

/**
 * Ana Sayfa: the clay home screen. Every number comes from real data (exams, today's
 * questions and goal, today's saved study minutes, days left to the exam).
 */
@Composable
fun PremiumHomeDashboard(
    exams: List<Exam>,
    onOpenLearning: (String, String) -> Unit,
    onOpenNewExam: () -> Unit = {},
    aiCoachAdvice: String = "",
    aiCoachDate: String = "",
    reviewAlertCount: Int = 0,
    learningDoneCount: Int = 0,
    learningTotalCount: Int = 0,
    daysLeft: Long? = null,
    todayQuestions: Int = 0,
    dailyGoal: Int? = null,
    dailyStudyGoalMinutes: Int = ClayHomeMath.DEFAULT_STUDY_GOAL_MINUTES,
    studyDays: List<StudyDay> = emptyList(),
    obp: Double? = null,
    targetTyt: Float? = null,
    targetAyt: Float? = null,
    daysLeftAyt: Long? = null,
    dailyTaggedErrorQuestDone: Boolean = false,
    reviewXpByDate: Map<String, Int> = emptyMap()
) {
    var type by remember { mutableStateOf(ExamType.TYT) }
    val todayDate = remember { java.time.LocalDate.now().toString() }
    val todayMinutes = studyDays.firstOrNull { it.date == todayDate }?.studyMinutes ?: 0
    val recentStudyDays = remember(studyDays) {
        val from = java.time.LocalDate.now().minusDays(13)
        studyDays.filter { day ->
            runCatching {
                val date = java.time.LocalDate.parse(day.date)
                !date.isBefore(from) && !date.isAfter(java.time.LocalDate.now())
            }.getOrDefault(false)
        }
    }
    val recentQuestionCount = recentStudyDays.sumOf { it.questionCount.coerceAtLeast(0) }
    val recentStudyMinutes = recentStudyDays.sumOf { it.studyMinutes.coerceAtLeast(0) }
    val averageMinutesPerQuestion = if (recentQuestionCount > 0)
        recentStudyMinutes.toDouble() / recentQuestionCount else null

    val all = remember(exams, type) { exams.filter { !it.isBranchExam && it.type == type }.sortedBy { it.date } }
    val latestExam = all.lastOrNull()
    val latest = latestExam?.totalNet
    val previous = all.getOrNull(all.lastIndex - 1)?.totalNet
    val change = if (latest != null && previous != null) latest - previous else null
    val goal = if (type == ExamType.TYT) targetTyt else targetAyt
    val countdown = if (type == ExamType.TYT) daysLeft else daysLeftAyt
    val recent = remember(all) { all.map { it.totalNet.toFloat() } }
    val average = remember(all) { all.map { it.totalNet }.takeIf { it.isNotEmpty() }?.average() }
    val best = remember(all) { all.maxOfOrNull { it.totalNet } }

    val repeatedWeakTopics = remember(all) {
        val recent = all.takeLast(3)
        if (recent.size < 3) emptyList() else {
            recent.flatMapIndexed { index, exam ->
                exam.subjects.flatMap { subject ->
                    subject.weakTopics.map { topic ->
                        (subject.subject to topic.trim()) to index
                    }
                }
            }.groupBy { it.first }.mapNotNull { (key, occurrences) ->
                if (occurrences.map { it.second }.distinct().size >= 3 && key.second.isNotBlank())
                    key else null
            }.distinct().take(4)
        }
    }

    BoxWithConstraints(modifier = Modifier.clayCanvas()) {
        val tabletLayout = maxWidth >= 840.dp
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (tabletLayout) 2 else 1),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = if (tabletLayout) 28.dp else YksTokens.Space.pageHorizontal,
                vertical = YksTokens.Space.pageVertical
            ),
            horizontalArrangement = Arrangement.spacedBy(if (tabletLayout) 20.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(YksTokens.Space.section + 2.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ClayHeader(
                    countdown = countdown,
                    type = type,
                    onTypeChange = { type = it },
                    modifier = Modifier.clayEnter(0)
                )
            }
            // The net trend is the visual centerpiece of Home, not a buried statistic.
            item(span = { GridItemSpan(maxLineSpan) }) {
                ClayNetCard(
                    type = type,
                    latest = latest,
                    change = change,
                    goal = goal,
                    recent = recent,
                    recentLabels = all.map { it.date },
                    modifier = Modifier.clayEnter(1)
                )
            }
            if (countdown != null && countdown >= 0L) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ClayNetProjectionCard(exams = all, daysLeft = countdown)
                }
            }
            if (countdown == null || countdown > 30L) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ClayMonthlyStrengthCard(exams = exams)
                }
            }
            if (countdown != null && countdown in 0L..30L) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ClayFinalMonthModeCard(
                        daysLeft = countdown,
                        exams = exams,
                        reviewAlertCount = reviewAlertCount,
                        onOpenLearning = onOpenLearning,
                        onOpenNewExam = onOpenNewExam
                    )
                }
            }
            if (latestExam != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ClayLastExamCard(exam = latestExam, modifier = Modifier.clayEnter(2))
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ClayExamStrategyCard(exam = latestExam)
                }
            }
            if (countdown == null || countdown > 30L) {
                // Keep today's activity and the streak as two independent cards.
                // On tablets the grid places them side by side; on phones they stack.
                item {
                    ClayHeroCard(
                        todayQuestions = todayQuestions,
                        dailyGoal = dailyGoal,
                        todayMinutes = todayMinutes,
                        dailyStudyGoalMinutes = dailyStudyGoalMinutes,
                        modifier = Modifier.clayEnter(3)
                    )
                }
                item {
                    ClayStreakCard(days = studyDays)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                ClayDailyPlanCard(
                    daysLeft = countdown,
                    todayQuestions = todayQuestions,
                    dailyGoal = dailyGoal,
                    todayMinutes = todayMinutes,
                    dailyStudyGoalMinutes = dailyStudyGoalMinutes,
                    reviewAlertCount = reviewAlertCount,
                    weakestTopic = repeatedWeakTopics.firstOrNull()?.second,
                    currentNet = latest,
                    targetNet = goal,
                    averageMinutesPerQuestion = averageMinutesPerQuestion
                )
            }
            if (countdown == null || countdown > 30L) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ClayWeeklyStudyCard(days = studyDays, goalMinutes = dailyStudyGoalMinutes)
                }
            }
            if (countdown == null || countdown > 30L) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ClayProductivityCard()
                }
            }
            if (countdown == null || countdown > 30L) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ClayXpLeagueCard(days = studyDays, dailyQuestionGoal = dailyGoal, dailyStudyGoalMinutes = dailyStudyGoalMinutes, dailyTaggedErrorQuestDone = dailyTaggedErrorQuestDone, reviewXpByDate = reviewXpByDate, examDates = exams.map { it.date })
                }
            }
            if (repeatedWeakTopics.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ClayRepeatedErrorCard(
                        topics = repeatedWeakTopics,
                        onOpen = onOpenLearning,
                        modifier = Modifier.clayEnter(3)
                    )
                }
            }
            if (countdown == null || countdown > 30L) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clayEnter(3),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DashboardMetric(
                        label = "Ortalama",
                        value = Fmt.net(average),
                        detail = "${all.size} deneme",
                        modifier = Modifier.weight(1f)
                    )
                    DashboardMetric(
                        label = "Rekor",
                        value = Fmt.net(best),
                        detail = "en yüksek net",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
                }
            }
            if (reviewAlertCount > 0 || aiCoachAdvice.isNotBlank()) {
                item {
                    ClayNextStepsCard(
                        reviewAlertCount = reviewAlertCount,
                        learningDoneCount = learningDoneCount,
                        learningTotalCount = learningTotalCount,
                        aiCoachAdvice = aiCoachAdvice,
                        aiCoachDate = aiCoachDate,
                        onOpenLearning = onOpenLearning,
                        modifier = Modifier.clayEnter(4)
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Spacer(modifier = Modifier.height(120.dp))
            }
        }
    }
}

@Composable
private fun ClayHeader(
    countdown: Long?,
    type: ExamType,
    onTypeChange: (ExamType) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Ana Sayfa", style = MaterialTheme.typography.headlineMedium, color = c.onSurface)
                Text(
                    "Hazırlık durumun ve net gelişimin",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant
                )
            }
            if (countdown != null && countdown >= 0L) {
                ClayCountdownBubble(countdown)
            }
        }
        ClayTypeToggle(type = type, onTypeChange = onTypeChange)
    }
}

@Composable
private fun ClayCountdownBubble(countdown: Long) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = Modifier
            .clayFloat(amplitudeDp = 2f, periodMs = 2800)
            .clayRaised(shape = shape, depth = 10.dp, tint = c.primaryContainer)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "$countdown",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = c.onPrimaryContainer
        )
        Text(
            text = "gün kaldı",
            style = MaterialTheme.typography.labelSmall,
            color = c.onPrimaryContainer.copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun ClayTypeToggle(type: ExamType, onTypeChange: (ExamType) -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(YksTokens.Shape.control + 4.dp)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(ExamType.TYT, ExamType.AYT).forEach { t ->
            val active = type == t
            Box(
                modifier = Modifier
                    .weight(1f)
                    .squishy(onClick = { onTypeChange(t) }, role = Role.Tab, pressedScaleX = 1.05f, pressedScaleY = 0.88f)
                    .then(
                        if (active) Modifier.clayRaised(shape = shape, depth = 9.dp, tint = c.primary)
                        else Modifier.clayInset(shape = shape)
                    )
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = t.label,
                    color = if (active) c.onPrimary else c.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}


@Composable
private fun ClayExamStrategyCard(exam: Exam) {
    val c = MaterialTheme.colorScheme
    val timed = remember(exam) {
        exam.subjects.mapNotNull { subject ->
            val attempted = subject.correct + subject.wrong
            if (subject.timeMinutes <= 0 || attempted <= 0) null
            else subject to (subject.net / subject.timeMinutes.toDouble())
        }
    }
    if (timed.size < 2) return
    val recommended = timed.sortedByDescending { it.second }
    val slowest = timed.maxByOrNull { it.first.timeMinutes.toDouble() / (it.first.correct + it.first.wrong).coerceAtLeast(1) }
    DashboardPanel(modifier = Modifier.fillMaxWidth(), accent = true) {
        Text("Deneme çözüm stratejisi", style = MaterialTheme.typography.titleMedium,
            color = c.onSurface, fontWeight = FontWeight.Bold)
        Text("Son denemende ölçtüğün süre ve net verisine göre verim sırası",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        recommended.forEachIndexed { index, pair ->
            val subject = pair.first
            val attempted = (subject.correct + subject.wrong).coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${index + 1}. ${subject.subject}", style = MaterialTheme.typography.bodyMedium,
                        color = c.onSurface, fontWeight = FontWeight.SemiBold)
                    Text("${subject.timeMinutes} dk · ${"%.1f".format(java.util.Locale("tr", "TR"), subject.timeMinutes.toDouble() / attempted)} dk/soru",
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
                Text("${"%.2f".format(java.util.Locale("tr", "TR"), pair.second)} net/dk",
                    style = MaterialTheme.typography.labelMedium, color = c.primary)
            }
        }
        slowest?.let { (subject, _) ->
            Text("En çok süre/soru: ${subject.subject}. Denemede bu dersin süresini kontrol et; tek deneme kesin karar değildir.",
                modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
                color = c.secondary)
        }
    }
}


@Composable
private fun ClayNetProjectionCard(exams: List<Exam>, daysLeft: Long) {
    val c = MaterialTheme.colorScheme
    val projection = remember(exams, daysLeft) {
        val points = exams.takeLast(5).mapNotNull { exam ->
            runCatching { java.time.LocalDate.parse(exam.date).toEpochDay() to exam.totalNet }.getOrNull()
        }
        if (points.size < 3 || points.map { it.first }.distinct().size < 2) null
        else {
            val meanX = points.map { it.first.toDouble() }.average()
            val meanY = points.map { it.second }.average()
            val denominator = points.sumOf { (x, _) -> (x - meanX) * (x - meanX) }
            val slope = if (denominator <= 0.0) 0.0 else
                points.sumOf { (x, y) -> (x - meanX) * (y - meanY) } / denominator
            val targetDay = java.time.LocalDate.now().plusDays(daysLeft).toEpochDay().toDouble()
            val maxNet = exams.lastOrNull()?.totalQuestions?.toDouble() ?: 120.0
            (meanY + slope * (targetDay - meanX)).coerceIn(0.0, maxNet)
        }
    }
    if (projection == null) return
    val current = exams.lastOrNull()?.totalNet ?: return
    DashboardPanel(modifier = Modifier.fillMaxWidth(), accent = true) {
        Text("YKS günü net projeksiyonu", style = MaterialTheme.typography.titleMedium,
            color = c.onSurface, fontWeight = FontWeight.Bold)
        Text("Son 5 denemenin tarihli doğrusal eğilimi · $daysLeft gün",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom) {
            Column {
                Text(Fmt.net(projection), style = MaterialTheme.typography.headlineMedium,
                    color = c.primary, fontWeight = FontWeight.ExtraBold)
                Text("tahmini net", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            }
            Text(
                (if (projection >= current) "+" else "") + Fmt.net(projection - current) + " net",
                style = MaterialTheme.typography.titleMedium,
                color = if (projection >= current) c.primary else c.error,
                fontWeight = FontWeight.Bold
            )
        }
        Text("Bu bir eğilim tahminidir; sınav sırası veya garanti sonuç değildir. En az 3 tarihli deneme gerekir.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

@Composable
private fun ClayLastExamCard(exam: Exam, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    DashboardPanel(modifier = modifier.fillMaxWidth(), accent = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("SON DENEME", style = MaterialTheme.typography.labelSmall,
                    color = c.onSurfaceVariant, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(exam.title, style = MaterialTheme.typography.titleMedium,
                    color = c.onSurface, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(exam.date, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.net(exam.totalNet), style = MaterialTheme.typography.headlineMedium,
                    color = c.primary, fontWeight = FontWeight.ExtraBold)
                Text("toplam net", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClayExamCount("Doğru", exam.totalCorrect, GainColor, Modifier.weight(1f))
            ClayExamCount("Yanlış", exam.totalWrong, c.error, Modifier.weight(1f))
            ClayExamCount("Boş", exam.totalBlank, c.onSurfaceVariant, Modifier.weight(1f))
        }
        val strongest = exam.subjects.sortedByDescending { it.net }.take(3)
        if (strongest.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                strongest.forEach { subject ->
                    Column(
                        modifier = Modifier.weight(1f).clayInset(RoundedCornerShape(14.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        Text(subject.subject, style = MaterialTheme.typography.labelSmall,
                            color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Fmt.net(subject.net), style = MaterialTheme.typography.titleMedium,
                            color = c.onSurface, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClayExamCount(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.clayInset(RoundedCornerShape(14.dp)).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value.toString(), style = MaterialTheme.typography.titleLarge,
            color = color, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ClayHeroCard(
    todayQuestions: Int,
    dailyGoal: Int?,
    todayMinutes: Int,
    dailyStudyGoalMinutes: Int,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    val goalReached = dailyGoal != null && dailyGoal > 0 && todayQuestions >= dailyGoal
    var celebrationVisible by remember { mutableStateOf(false) }
    LaunchedEffect(goalReached) {
        if (goalReached) {
            celebrationVisible = true
            kotlinx.coroutines.delay(2200)
            celebrationVisible = false
        } else celebrationVisible = false
    }
    val questionLabel = if (dailyGoal != null && dailyGoal > 0) "$todayQuestions/$dailyGoal" else "$todayQuestions"
    val timeLabel = ClayHomeMath.formatStudyTime(todayMinutes)
    DashboardPanel(modifier = modifier.fillMaxWidth(), accent = false) {
        AnimatedVisibility(visible = celebrationVisible) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(30.dp)) {
                    val colors = listOf(c.primary, c.secondary, c.tertiary, c.error)
                    repeat(22) { index ->
                        val x = size.width * ((index * 37 % 100) / 100f)
                        val y = (index * 19 % 27).dp.toPx()
                        drawCircle(colors[index % colors.size], radius = 3.dp.toPx(),
                            center = Offset(x, y))
                    }
                }
                Text("🎉 Günlük hedef tamamlandı!", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, color = c.primary)
            }
        }
        Text("Bugün", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ClayDualRing(
                outer = ClayHomeMath.fraction(todayQuestions, dailyGoal),
                inner = ClayHomeMath.studyFraction(todayMinutes, dailyStudyGoalMinutes),
                outerColor = c.primary,
                innerColor = c.secondary,
                modifier = Modifier.size(236.dp).clayFloat()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = questionLabel,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.primary
                    )
                    Text("soru", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "⏱ $timeLabel",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.secondary
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Dış halka: günlük soru hedefi · İç halka: günlük çalışma süresi",
            style = MaterialTheme.typography.labelSmall,
            color = c.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Çalışma süresi ölçeği: ${dailyStudyGoalMinutes / 60}s",
            style = MaterialTheme.typography.labelMedium,
            color = c.secondary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        if (dailyGoal == null || dailyGoal <= 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Günlük hedefini ayarlardan belirle.",
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun ClayStreakCard(days: List<StudyDay>) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val freezeRepository = remember(context) {
        com.deniz0706.ykstakip.data.StreakFreezeRepository(context)
    }
    val today = remember { java.time.LocalDate.now() }
    val activeDates = remember(days) {
        days.filter { it.studyMinutes > 0 || it.questionCount > 0 }
            .mapNotNull { runCatching { java.time.LocalDate.parse(it.date) }.getOrNull() }
            .toSet() + freezeRepository.frozenDates()
    }
    val currentStreak = remember(activeDates, today) {
        var cursor = if (today in activeDates) today else today.minusDays(1)
        var count = 0
        while (cursor in activeDates) {
            count++
            cursor = cursor.minusDays(1)
        }
        count
    }
    val longestStreak = remember(activeDates) {
        var best = 0
        var run = 0
        var previous: java.time.LocalDate? = null
        activeDates.sorted().forEach { date ->
            run = if (previous?.plusDays(1) == date) run + 1 else 1
            best = maxOf(best, run)
            previous = date
        }
        best
    }
    DashboardPanel(modifier = Modifier.fillMaxWidth(), accent = false) {
        Text(
            "Çalışma serisi",
            style = MaterialTheme.typography.titleMedium,
            color = c.onSurface,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DashboardRing(
                fraction = (currentStreak / 7f).coerceIn(0f, 1f),
                center = currentStreak.toString(),
                caption = "gün",
                diameter = 200.dp
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (currentStreak == 0) "Yeni bir seri başlat." else "Serini korumaya devam et.",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("7 günlük hedef", style = MaterialTheme.typography.labelSmall,
                color = c.onSurfaceVariant)
            Text("Rekor: $longestStreak gün", style = MaterialTheme.typography.labelSmall,
                color = c.primary, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ClayNetCard(
    type: ExamType,
    latest: Double?,
    change: Double?,
    goal: Float?,
    recent: List<Float>,
    recentLabels: List<String>,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    var selectedRange by remember { mutableStateOf("10") }
    val visibleRecent = remember(recent, selectedRange) {
        when (selectedRange) {
            "7" -> recent.takeLast(7)
            "10" -> recent.takeLast(10)
            "30" -> recent.takeLast(30)
            else -> recent
        }
    }
    val visibleLabels = remember(recentLabels, selectedRange) {
        when (selectedRange) {
            "7" -> recentLabels.takeLast(7)
            "10" -> recentLabels.takeLast(10)
            "30" -> recentLabels.takeLast(30)
            else -> recentLabels
        }
    }
    DashboardPanel(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${type.name} Net Özeti", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
            goal?.let { g ->
                Text("Hedef: $g", style = MaterialTheme.typography.labelMedium, color = c.primary)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = latest ?: 0.0,
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) },
                    label = "hero-net"
                ) { value ->
                    Text(Fmt.net(value), style = MaterialTheme.typography.displayLarge, color = c.onSurface)
                }
                Spacer(Modifier.height(8.dp))
                if (change != null) {
                    Text(
                        text = if (change >= 0) "↗ ${Fmt.netWithSign(change)} net" else "↘ ${Fmt.netWithSign(change)} net",
                        color = if (change >= 0) GainColor else c.error,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text("İlk denemeni ekle", color = c.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                }
                if (goal != null && goal > 0f && latest != null) {
                    Spacer(Modifier.height(7.dp))
                    val gap = goal.toDouble() - latest
                    Text(
                        text = if (gap > 0.0) "Hedefe ${Fmt.net(gap)} net kaldı"
                            else "Hedefin ${Fmt.net(-gap)} net üzerindesin",
                        color = if (gap > 0.0) c.primary else GainColor,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            DashboardRing(
                fraction = if (goal != null && goal > 0f) ((latest ?: 0.0) / goal).toFloat() else 0f,
                center = latest?.let { Fmt.net(it) } ?: "—",
                caption = if (goal != null) "net" else "başlangıç",
                diameter = 112.dp
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            listOf("7", "10", "30", "Tümü").forEach { option ->
                FilterChip(
                    selected = selectedRange == option,
                    onClick = { selectedRange = option },
                    label = { Text(option) }
                )
            }
        }
        if (visibleRecent.size >= 2) {
            Spacer(Modifier.height(14.dp))
            NetTrendChart(
                values = visibleRecent.map { it.toDouble() },
                labels = visibleLabels,
                target = goal,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                if (selectedRange == "Tümü") "Tüm denemeler · Net gelişimi" else "Son ${visibleRecent.size} deneme · Net gelişimi",
                style = MaterialTheme.typography.labelSmall,
                color = c.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ClayNextStepsCard(
    reviewAlertCount: Int,
    learningDoneCount: Int,
    learningTotalCount: Int,
    aiCoachAdvice: String,
    aiCoachDate: String,
    onOpenLearning: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    DashboardPanel(modifier = modifier.fillMaxWidth()) {
        Text("Sıradaki Adımlar", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        if (reviewAlertCount > 0) {
            ClayActionRow(
                glyph = "↻",
                title = "Tekrar önerileri ($reviewAlertCount)",
                subtitle = "$learningDoneCount/$learningTotalCount kazanım tamamlandı",
                accent = c.secondary,
                onClick = { onOpenLearning("TYT", "") }
            )
            Spacer(Modifier.height(12.dp))
        }
        if (aiCoachAdvice.isNotBlank()) {
            Text(
                text = aiCoachAdvice,
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (aiCoachDate.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Son değerlendirme · $aiCoachDate",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ClayActionRow(glyph: String, title: String, subtitle: String, accent: Color, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(YksTokens.Shape.card)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .squishy(onClick = onClick, pressedScaleX = 1.03f, pressedScaleY = 0.93f)
            .clayInset(shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(glyph, style = MaterialTheme.typography.titleLarge, color = accent)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = c.onSurface)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
                lineHeight = 18.sp
            )
        }
    }
}


@Composable
private fun ClayWeeklyStudyCard(days: List<StudyDay>, goalMinutes: Int) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val freezeRepository = remember(context) { com.deniz0706.ykstakip.data.StreakFreezeRepository(context) }
    var frozenToday by remember { mutableStateOf(freezeRepository.isFrozen(java.time.LocalDate.now().toString())) }
    val remainingFreezes = freezeRepository.remainingThisMonth()
    val today = remember { java.time.LocalDate.now() }
    val byDate = remember(days) { days.associateBy { it.date } }
    val entries = remember(days, today) {
        (6 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            date to (byDate[date.toString()]?.studyMinutes ?: 0)
        }
    }
    val totalMinutes = entries.sumOf { it.second }
    val averageMinutes = totalMinutes / 7
    val activeDates = remember(days, frozenToday) {
        days.filter { it.studyMinutes > 0 || it.questionCount > 0 }
            .mapNotNull { runCatching { java.time.LocalDate.parse(it.date) }.getOrNull() }
            .toSet() + freezeRepository.frozenDates()
    }
    val frozenDateKeys = remember(frozenToday) { freezeRepository.frozenDates().map { it.toString() }.toSet() }
    val currentStreak = remember(activeDates, today) {
        var cursor = if (today in activeDates) today else today.minusDays(1)
        var count = 0
        while (cursor in activeDates) {
            count++
            cursor = cursor.minusDays(1)
        }
        count
    }
    val longestStreak = remember(activeDates) {
        var best = 0
        var run = 0
        var previous: java.time.LocalDate? = null
        activeDates.sorted().forEach { date ->
            run = if (previous?.plusDays(1) == date) run + 1 else 1
            best = maxOf(best, run)
            previous = date
        }
        best
    }
    val heatmapStart = remember(today) {
        today.with(java.time.DayOfWeek.MONDAY).minusWeeks(15)
    }
    val heatmapDates = remember(heatmapStart) {
        (0 until 112).map { heatmapStart.plusDays(it.toLong()) }
    }
    DashboardPanel(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Çalışma ritmi", style = MaterialTheme.typography.titleMedium,
                    color = c.onSurface, fontWeight = FontWeight.SemiBold)
                Text("Son 7 gün", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(ClayHomeMath.formatStudyTime(totalMinutes), style = MaterialTheme.typography.titleLarge,
                    color = c.primary, fontWeight = FontWeight.Bold)
                Text("toplam süre", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(14.dp))
        Canvas(Modifier.fillMaxWidth().height(88.dp)) {
            val maximum = maxOf(goalMinutes, entries.maxOfOrNull { it.second } ?: 0, 1).toFloat()
            val slot = size.width / entries.size
            val barWidth = slot * 0.48f
            val targetY = size.height * (1f - goalMinutes / maximum)
            drawLine(
                color = c.secondary.copy(alpha = 0.45f),
                start = androidx.compose.ui.geometry.Offset(0f, targetY),
                end = androidx.compose.ui.geometry.Offset(size.width, targetY),
                strokeWidth = 1.5.dp.toPx()
            )
            entries.forEachIndexed { index, entry ->
                val height = (entry.second / maximum * size.height).coerceAtLeast(if (entry.second > 0) 4.dp.toPx() else 0f)
                val left = slot * index + (slot - barWidth) / 2f
                drawRoundRect(
                    color = if (entry.first == today) c.primary else c.primary.copy(alpha = 0.58f),
                    topLeft = androidx.compose.ui.geometry.Offset(left, size.height - height),
                    size = androidx.compose.ui.geometry.Size(barWidth, height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            entries.forEach { (date, _) ->
                Text(
                    date.format(java.time.format.DateTimeFormatter.ofPattern("EE", java.util.Locale("tr", "TR"))),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (date == today) c.primary else c.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).clayInset(RoundedCornerShape(14.dp)).padding(10.dp)) {
                Text("Mevcut seri", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                AnimatedContent(
                    targetState = currentStreak,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) },
                    label = "streak-increase"
                ) { streakValue ->
                    Text("$streakValue gün", style = MaterialTheme.typography.titleLarge,
                        color = c.primary, fontWeight = FontWeight.Bold)
                }
            }
            Column(Modifier.weight(1f).clayInset(RoundedCornerShape(14.dp)).padding(10.dp)) {
                Text("En uzun seri", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                Text("$longestStreak gün", style = MaterialTheme.typography.titleLarge,
                    color = c.onSurface, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text("Seri dondurma · bu ay $remainingFreezes / 2 hak",
                style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            androidx.compose.material3.TextButton(
                enabled = !frozenToday && today !in activeDates &&
                    today.minusDays(1) in activeDates && remainingFreezes > 0,
                onClick = {
                    frozenToday = freezeRepository.freezeTodayIfEligible(
                        hasTodayActivity = today in activeDates,
                        hasYesterdayActivity = today.minusDays(1) in activeDates
                    )
                }
            ) { Text(if (frozenToday) "Bugün korundu" else "Seriyi dondur") }
        }
        Spacer(Modifier.height(14.dp))
        Text("Son 16 hafta", style = MaterialTheme.typography.labelMedium,
            color = c.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
        Canvas(Modifier.fillMaxWidth().height(112.dp)) {
            val gap = 3.dp.toPx()
            val cell = minOf((size.width - gap * 6) / 7f, (size.height - gap * 15) / 16f)
            val gridWidth = cell * 7 + gap * 6
            val left = (size.width - gridWidth) / 2f
            heatmapDates.forEachIndexed { index, date ->
                val day = byDate[date.toString()]
                val amount = (day?.studyMinutes ?: 0) + (day?.questionCount ?: 0) * 2
                val intensity = when {
                    amount <= 0 -> 0.10f
                    amount < 40 -> 0.32f
                    amount < 100 -> 0.58f
                    else -> 0.92f
                }
                val column = index % 7
                val row = index / 7
                drawRoundRect(
                    color = when {
                        date.isAfter(today) -> c.onSurface.copy(alpha = 0.035f)
                        date.toString() in frozenDateKeys -> c.secondary
                        else -> c.primary.copy(alpha = intensity)
                    },
                    topLeft = androidx.compose.ui.geometry.Offset(
                        left + column * (cell + gap), row * (cell + gap)
                    ),
                    size = androidx.compose.ui.geometry.Size(cell, cell),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Daha az", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            Text("Daha çok çalışma", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Günlük ölçek: ${goalMinutes / 60}s", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            Text("Günlük ort.: ${ClayHomeMath.formatStudyTime(averageMinutes)}", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun ClayRepeatedErrorCard(
    topics: List<Pair<String, String>>,
    onOpen: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    DashboardPanel(modifier = modifier.fillMaxWidth(), accent = true) {
        Text("Tekrar eden hatalar", style = MaterialTheme.typography.titleMedium,
            color = c.onSurface, fontWeight = FontWeight.Bold)
        Text("Son 3 denemede aynı kazanımda tekrar yanlış yaptın.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        topics.forEach { (subject, topic) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(subject, style = MaterialTheme.typography.labelMedium,
                        color = c.primary, fontWeight = FontWeight.SemiBold)
                    Text(topic, style = MaterialTheme.typography.bodyMedium, color = c.onSurface)
                }
                androidx.compose.material3.TextButton(onClick = { onOpen(subject, topic) }) {
                    Text("Tekrara al")
                }
            }
        }
    }
}



/** Offline motivation layer derived from existing StudyDay records. */
@Composable
private fun ClayXpLeagueCard(
    days: List<StudyDay>,
    dailyQuestionGoal: Int?,
    dailyStudyGoalMinutes: Int,
    dailyTaggedErrorQuestDone: Boolean,
    reviewXpByDate: Map<String, Int>,
    examDates: List<String> = emptyList()
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val today = java.time.LocalDate.now()
    val normalized = remember(days) {
        days.mapNotNull { day ->
            runCatching { java.time.LocalDate.parse(day.date) to day }.getOrNull()
        }.toMap()
    }
    val examLocalDates = remember(examDates) {
        examDates.mapNotNull { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
    }
    val taggedDates by androidx.compose.runtime.produceState(
        initialValue = emptySet<java.time.LocalDate>(), appContext
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                com.deniz0706.ykstakip.data.LearningRepository.getInstance(appContext)
                    .questions()
                    .asSequence()
                    .filter { it.errorReason.isNotBlank() }
                    .mapNotNull { card ->
                        // createdAt may contain a timestamp; XP is grouped by its calendar date.
                        runCatching { java.time.LocalDate.parse(card.createdAt.take(10)) }.getOrNull()
                    }
                    .toSet()
            }.getOrDefault(emptySet())
        }
    }
    val activity = remember(normalized, reviewXpByDate, taggedDates, dailyTaggedErrorQuestDone, examLocalDates, today) {
        val keys = buildSet {
            addAll(normalized.keys)
            add(today)
            addAll(examLocalDates)
            addAll(taggedDates)
            reviewXpByDate.keys.forEach { key ->
                runCatching { java.time.LocalDate.parse(key) }.getOrNull()?.let(::add)
            }
        }
        keys.associateWith { date ->
            val day = normalized[date]
            XpRules.DayActivity(
                questions = day?.questionCount?.coerceAtLeast(0) ?: 0,
                minutes = day?.studyMinutes?.coerceAtLeast(0) ?: 0,
                taggedError = date in taggedDates || (date == today && dailyTaggedErrorQuestDone),
                reviews = ((reviewXpByDate[date.toString()] ?: 0).coerceAtLeast(0) /
                    XpRules.XP_PER_REVIEW)
            )
        }
    }
    val weeklyBonuses = remember(activity, examLocalDates, dailyQuestionGoal, dailyStudyGoalMinutes) {
        XpRules.weeklyBonuses(activity, examLocalDates, dailyQuestionGoal, dailyStudyGoalMinutes)
    }
    val xpFor: (java.time.LocalDate) -> Int = { date ->
        XpRules.dayXp(activity[date] ?: XpRules.DayActivity(), reviewXpByDate[date.toString()] ?: 0) +
            (weeklyBonuses[date] ?: 0)
    }

    // Rolling 7-day league window, oldest to newest.
    val currentWeek = (6L downTo 0L).map { today.minusDays(it) }
    val previousWeek = (13L downTo 7L).map { today.minusDays(it) }
    val weekXp = currentWeek.map { xpFor(it) }
    val currentTotal = weekXp.sum()
    val previousTotal = previousWeek.sumOf { xpFor(it) }
    val lifetimeXp = activity.keys.sumOf { xpFor(it) }
    val level = lifetimeXp / 1000 + 1
    val nextLevelProgress = (lifetimeXp % 1000) / 1000f
    val weekly = XpRules.weeklyTier(currentTotal)
    val lifetimeTier = when {
        lifetimeXp >= 200000 -> "Efsane"
        lifetimeXp >= 125000 -> "Usta"
        lifetimeXp >= 75000 -> "Elmas"
        lifetimeXp >= 50000 -> "Platin"
        lifetimeXp >= 25000 -> "Altın"
        lifetimeXp >= 10000 -> "Gümüş"
        else -> "Bronz"
    }
    val lifetimeFloor = when {
        lifetimeXp >= 200000 -> 200000
        lifetimeXp >= 125000 -> 125000
        lifetimeXp >= 75000 -> 75000
        lifetimeXp >= 50000 -> 50000
        lifetimeXp >= 25000 -> 25000
        lifetimeXp >= 10000 -> 10000
        else -> 0
    }
    val lifetimeNext = listOf(10000, 25000, 50000, 75000, 125000, 200000)
        .firstOrNull { lifetimeXp < it }
    val lifetimeProgress = if (lifetimeNext == null) 1f else
        ((lifetimeXp - lifetimeFloor).toFloat() / (lifetimeNext - lifetimeFloor).coerceAtLeast(1))
            .coerceIn(0f, 1f)

    val calendarWeek = (0L..6L).map { XpRules.weekStart(today).plusDays(it) }
        .filterNot { it.isAfter(today) }
    val examDone = examLocalDates.any { it in calendarWeek }
    val weekQuestions = currentWeek.sumOf { normalized[it]?.questionCount?.coerceAtLeast(0) ?: 0 }
    val weekMinutes = currentWeek.sumOf { normalized[it]?.studyMinutes?.coerceAtLeast(0) ?: 0 }
    val calendarQuestions = calendarWeek.sumOf { activity[it]?.questions ?: 0 }
    val calendarMinutes = calendarWeek.sumOf { activity[it]?.minutes ?: 0 }
    val questionTargetWeek = (dailyQuestionGoal ?: 0).coerceAtLeast(0) * 7
    val minuteTargetWeek = dailyStudyGoalMinutes.coerceAtLeast(0) * 7
    val hasRingGoal = questionTargetWeek > 0 || minuteTargetWeek > 0
    val ringsDone = hasRingGoal &&
        (questionTargetWeek == 0 || calendarQuestions >= questionTargetWeek) &&
        (minuteTargetWeek == 0 || calendarMinutes >= minuteTargetWeek)
    val ringsDetail = buildList {
        if (questionTargetWeek > 0) add("soru %${questPercent(calendarQuestions, questionTargetWeek)}")
        if (minuteTargetWeek > 0) add("süre %${questPercent(calendarMinutes, minuteTargetWeek)}")
    }.joinToString(" · ")
    val streak = run {
        var count = 0
        var cursor = today
        while (normalized[cursor]?.let { it.questionCount > 0 || it.studyMinutes > 0 } == true) {
            count++
            cursor = cursor.minusDays(1)
        }
        count
    }
    val monthRecords = (0L..29L).mapNotNull { normalized[today.minusDays(it)] }
    val monthQuestions = monthRecords.sumOf { it.questionCount.coerceAtLeast(0) }
    val monthMinutes = monthRecords.sumOf { it.studyMinutes.coerceAtLeast(0) }
    val numberFormat = remember { java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr", "TR")) }
    val levelPrefs = remember(context) {
        context.getSharedPreferences("yks_level_celebration", android.content.Context.MODE_PRIVATE)
    }
    var levelUpVisible by remember { mutableStateOf(false) }
    LaunchedEffect(level) {
        val previousLevel = levelPrefs.getInt("last_seen_level", level)
        if (level > previousLevel) {
            levelUpVisible = true
            levelPrefs.edit().putInt("last_seen_level", level).apply()
            kotlinx.coroutines.delay(2400L)
            levelUpVisible = false
        } else {
            levelPrefs.edit().putInt("last_seen_level", level).apply()
        }
    }
    val c = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = c.surface,
        tonalElevation = 2.dp
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AnimatedVisibility(levelUpVisible) {
                Surface(shape = RoundedCornerShape(14.dp), color = c.primaryContainer) {
                    Text(
                        "🎉 SEVİYE ATLADIN · SEVİYE $level",
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = c.onPrimaryContainer,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Çalışma XP'si", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, color = c.onSurface)
                    Text("1 dk = 1 XP · 1 soru = 1 XP · tekrar = 5 XP · görevler bonus",
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("$lifetimeXp XP", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold, color = c.primary)
                    Text("Seviye $level", style = MaterialTheme.typography.labelMedium,
                        color = c.onSurfaceVariant)
                    TextButton(onClick = {
                        runCatching {
                            com.deniz0706.ykstakip.data.WeeklySummaryShare.share(context, days)
                        }.onFailure {
                            Toast.makeText(context, "Haftalık özet oluşturulamadı.", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Haftalık özeti paylaş") }
                }
            }
            LinearProgressIndicator(
                progress = { nextLevelProgress },
                modifier = Modifier.fillMaxWidth().height(7.dp),
                color = c.primary, trackColor = c.surfaceVariant
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Seviye ${level + 1}'e ilerleme", style = MaterialTheme.typography.labelSmall,
                    color = c.onSurfaceVariant)
                Text("${lifetimeXp % 1000}/1000 XP", style = MaterialTheme.typography.labelSmall,
                    color = c.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).background(c.surfaceVariant.copy(alpha = .55f),
                    RoundedCornerShape(15.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("HAFTALIK LİG", style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold, color = c.onSurfaceVariant)
                    Text(weekly.name, style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold, color = c.primary)
                    Text("${numberFormat.format(currentTotal)} XP · son 7 gün",
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    LinearProgressIndicator(progress = { weekly.progress },
                        modifier = Modifier.fillMaxWidth().height(5.dp))
                    Text(weekly.nextFloor?.let { "Sonraki lig: ${numberFormat.format(it)} XP" }
                        ?: "En üst haftalık ligdesin.",
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
                Column(Modifier.weight(1f).background(c.surfaceVariant.copy(alpha = .55f),
                    RoundedCornerShape(15.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("TÜM ZAMANLAR", style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold, color = c.onSurfaceVariant)
                    Text(lifetimeTier, style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold, color = c.tertiary)
                    Text("${numberFormat.format(lifetimeXp)} XP · toplam",
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    LinearProgressIndicator(progress = { lifetimeProgress },
                        modifier = Modifier.fillMaxWidth().height(5.dp), color = c.tertiary)
                    Text(lifetimeNext?.let { "Sonraki lig: ${numberFormat.format(it)} XP" }
                        ?: "En üst tüm zamanlar ligindesin.",
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
            }
            Text("Haftalık görevler", style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold, color = c.onSurface)
            ClayWeeklyQuestRow(examDone, "Bu hafta deneme ekle", "", XpRules.WEEKLY_EXAM_XP)
            ClayWeeklyQuestRow(ringsDone, "Haftalık soru ve süre halkalarını doldur",
                if (hasRingGoal) ringsDetail else "Ayarlardan günlük hedef belirle",
                XpRules.WEEKLY_RINGS_XP)
            Text("Haftalık hedef halkaları", style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold, color = c.onSurface)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                if (dailyQuestionGoal != null && dailyQuestionGoal > 0) {
                    DashboardRing(
                        fraction = (weekQuestions.toFloat() / (dailyQuestionGoal * 7f)).coerceIn(0f, 1f),
                        center = "${(weekQuestions * 100 / (dailyQuestionGoal * 7)).coerceAtMost(999)}%",
                        caption = "soru", diameter = 104.dp
                    )
                }
                DashboardRing(
                    fraction = if (dailyStudyGoalMinutes > 0)
                        (weekMinutes.toFloat() / (dailyStudyGoalMinutes * 7f)).coerceIn(0f, 1f) else 0f,
                    center = if (dailyStudyGoalMinutes > 0)
                        "${(weekMinutes * 100 / (dailyStudyGoalMinutes * 7)).coerceAtMost(999)}%" else "—",
                    caption = "süre", diameter = 104.dp
                )
            }
            Row(Modifier.fillMaxWidth().height(76.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Bottom) {
                weekXp.forEachIndexed { index, value ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom) {
                        Text(value.toString(), style = MaterialTheme.typography.labelSmall,
                            color = c.onSurfaceVariant, maxLines = 1)
                        Box(Modifier.fillMaxWidth().height(
                            (8 + 48f * value / (weekXp.maxOrNull()?.coerceAtLeast(1) ?: 1)).dp
                        ).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(if (index == 6) c.primary else c.primary.copy(alpha = .42f)))
                        Text(currentWeek[index].dayOfWeek.getDisplayName(
                            java.time.format.TextStyle.NARROW, java.util.Locale("tr", "TR")),
                            style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    }
                }
            }
            val difference = currentTotal - previousTotal
            Text(
                if (difference >= 0) "Geçen haftanın hayaletini $difference XP geçtin."
                else "Geçen haftanın hayaletine ${-difference} XP kaldı.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "7 gün seri" to (streak >= 7),
                    "1000 soru" to (days.sumOf { it.questionCount.coerceAtLeast(0) } >= 1000),
                    "50 saat" to (days.sumOf { it.studyMinutes.coerceAtLeast(0) } >= 3000)
                ).forEach { (label, earned) ->
                    Surface(shape = RoundedCornerShape(12.dp),
                        color = if (earned) c.primaryContainer else c.surfaceVariant) {
                        Text(if (earned) "★ $label" else "☆ $label",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (earned) c.onPrimaryContainer else c.onSurfaceVariant)
                    }
                }
            }
            Text(
                "Son 30 gün: ${monthRecords.count { it.questionCount > 0 || it.studyMinutes > 0 }} çalışma günü · " +
                    "$monthQuestions soru · ${monthMinutes / 60}s ${monthMinutes % 60}dk",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ClayWeeklyQuestRow(done: Boolean, title: String, detail: String, xp: Int) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(if (done) "✓  $title" else title,
                color = if (done) c.primary else c.onSurface,
                style = MaterialTheme.typography.bodyMedium)
            if (detail.isNotBlank()) {
                Text(detail, color = c.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
        }
        Text(if (done) "+$xp XP" else "$xp XP",
            color = if (done) c.primary else c.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall)
    }
}

private fun questPercent(value: Int, target: Int): Int =
    if (target <= 0) 0 else (value * 100 / target).coerceAtMost(999)

@Composable
private fun ClayDailyPlanCard(
    daysLeft: Long?,
    todayQuestions: Int,
    dailyGoal: Int?,
    todayMinutes: Int,
    dailyStudyGoalMinutes: Int,
    reviewAlertCount: Int,
    weakestTopic: String?,
    currentNet: Double?,
    targetNet: Float?,
    averageMinutesPerQuestion: Double?
) {
    val c = MaterialTheme.colorScheme
    val questionTarget = dailyGoal?.coerceAtLeast(0) ?: 0
    val questionsRemaining = (questionTarget - todayQuestions).coerceAtLeast(0)
    val minutesRemaining = (dailyStudyGoalMinutes - todayMinutes).coerceAtLeast(0)
    DashboardPanel(modifier = Modifier.fillMaxWidth(), accent = true) {
        Text("Bugünün çalışma planı", style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold, color = c.onSurface)
        Text(
            when {
                daysLeft == null -> "Sınav tarihi ayarlandığında geri sayım ve tempo burada görünür."
                daysLeft < 0 -> "Sınav tarihi geçti. Yeni hedef tarihini ayarlayabilirsin."
                daysLeft == 0L -> "Sınav günü. Yeni konu yerine sakin tekrar ve hazırlık."
                else -> "Sınava $daysLeft gün kaldı."
            },
            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Kalan soru", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                Text(if (dailyGoal == null || dailyGoal <= 0) "Hedef yok" else "$questionsRemaining",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = c.primary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Kalan süre", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                Text("${minutesRemaining / 60}s ${minutesRemaining % 60}dk",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = c.secondary)
            }
        }
        if (daysLeft != null && daysLeft > 0 && currentNet != null && targetNet != null && targetNet > currentNet) {
            val netGap = targetNet.toDouble() - currentNet
            val dailyNetPace = netGap / daysLeft.toDouble()
            DashboardPanel(modifier = Modifier.fillMaxWidth(), accent = false) {
                Text("Hedef net temposu", style = MaterialTheme.typography.labelLarge,
                    color = c.onSurface, fontWeight = FontWeight.Bold)
                Text("+${Fmt.net(dailyNetPace)} net/gün",
                    style = MaterialTheme.typography.titleLarge, color = c.primary,
                    fontWeight = FontWeight.ExtraBold)
                val extraCorrectPerDay = netGap / daysLeft.toDouble()
                val extraMinutesPerDay = averageMinutesPerQuestion?.times(extraCorrectPerDay)
                Text("${Fmt.net(netGap)} net fark · $daysLeft gün.",
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                Text(
                    "Son 14 günlük çalışma hızına göre günde yaklaşık ${Fmt.net(extraCorrectPerDay)} ek doğru soru" +
                        (extraMinutesPerDay?.let { " · ${it.toInt().coerceAtLeast(1)} dk ek süre" } ?: " · süre tahmini için soru ve çalışma kaydı gerekli"),
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant
                )
            }
        }
        if (reviewAlertCount > 0) {
            Text("$reviewAlertCount tekrar kartı bekliyor.",
                style = MaterialTheme.typography.bodyMedium, color = c.primary)
        } else {
            Text("Bugün bekleyen tekrar görünmüyor.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        if (!weakestTopic.isNullOrBlank()) {
            Text("Öncelikli zayıf konu: $weakestTopic",
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                color = c.onSurface)
        }
        if (dailyGoal != null && dailyGoal > 0) {
            LinearProgressIndicator(
                progress = { (todayQuestions.toFloat() / dailyGoal).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = c.primary, trackColor = c.surfaceVariant
            )
        }
    }
}
@Composable
private fun ClayMonthlyStrengthCard(exams: List<Exam>) {
    val c = MaterialTheme.colorScheme
    val today = remember { java.time.LocalDate.now() }
    val monthly = remember(exams, today) {
        exams.filter { exam ->
            runCatching {
                val date = java.time.LocalDate.parse(exam.date)
                !date.isBefore(today.minusDays(29)) && !date.isAfter(today)
            }.getOrDefault(false)
        }
    }
    val strongest = remember(monthly) {
        monthly.flatMap { exam ->
            exam.subjects.mapNotNull { subject ->
                if (subject.questionCount <= 0) null
                else subject.subject to (subject.net / subject.questionCount)
            }
        }.groupBy({ it.first }, { it.second })
            .mapNotNull { (name, ratios) ->
                ratios.takeIf { it.isNotEmpty() }?.let { name to it.average() }
            }.maxByOrNull { it.second }
    }
    if (monthly.isEmpty() || strongest == null) return
    DashboardPanel(modifier = Modifier.fillMaxWidth(), accent = true) {
        Text("En güçlü ders · son 30 gün", style = MaterialTheme.typography.titleMedium,
            color = c.onSurface, fontWeight = FontWeight.Bold)
        Text(strongest.first, style = MaterialTheme.typography.headlineSmall,
            color = c.primary, fontWeight = FontWeight.ExtraBold)
        Text("%${"%.1f".format(java.util.Locale("tr", "TR"), strongest.second * 100)} ortalama net verimi",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        Text("${monthly.size} deneme verisi kullanıldı. Dersler farklı soru sayılarında olduğu için net/soru oranı karşılaştırıldı.",
            style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
    }
}

@Composable
private fun ClayProductivityCard() {
    val context = LocalContext.current
    val summary = remember(context) {
        val cutoff = java.time.LocalDate.now().minusDays(29)
        val sessions = com.deniz0706.ykstakip.data.ProductivityLogRepository(context).recent()
            .filter { entry ->
                runCatching { !java.time.LocalDate.parse(entry.date).isBefore(cutoff) }.getOrDefault(false)
            }
        com.deniz0706.ykstakip.data.ProductivityAnalytics.summarize(sessions)
    }
    if (summary.sessionCount == 0) return
    val c = MaterialTheme.colorScheme
    DashboardPanel(modifier = Modifier.fillMaxWidth(), accent = false) {
        Text("Verimlilik · son 30 gün", style = MaterialTheme.typography.titleMedium,
            color = c.onSurface, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("En verimli gün", style = MaterialTheme.typography.labelSmall,
                    color = c.onSurfaceVariant)
                Text(summary.bestDayName ?: "—", style = MaterialTheme.typography.titleMedium,
                    color = c.primary, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text("En verimli saat aralığı", style = MaterialTheme.typography.labelSmall,
                    color = c.onSurfaceVariant)
                Text(summary.bestTimeRange ?: "—", style = MaterialTheme.typography.titleMedium,
                    color = c.primary, fontWeight = FontWeight.Bold)
            }
        }
        Text("${summary.sessionCount} zamanlı oturum · ${summary.totalQuestions} soru · ${summary.totalMinutes / 60} sa ${summary.totalMinutes % 60} dk",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        Text(
            if (summary.totalQuestions > 0)
                "Gün ve saat sıralaması, oturum sırasında eklenen soru sayısına göre hesaplanır."
            else "Henüz oturumlara soru eklenmemiş; şimdilik çalışma süresi üzerinden sıralanıyor.",
            style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant
        )
    }
}



@Composable
private fun ClayFinalMonthModeCard(
    daysLeft: Long,
    exams: List<Exam>,
    reviewAlertCount: Int,
    onOpenLearning: (String, String) -> Unit,
    onOpenNewExam: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    val today = java.time.LocalDate.now()
    val recentExamCount = exams.count { exam ->
        runCatching {
            val date = java.time.LocalDate.parse(exam.date)
            !date.isBefore(today.minusDays(6)) && !date.isAfter(today)
        }.getOrDefault(false)
    }
    DashboardPanel(modifier = Modifier.fillMaxWidth(), accent = true) {
        Text("SON 30 GÜN · SINAV MODU", style = MaterialTheme.typography.labelLarge,
            color = c.primary, fontWeight = FontWeight.ExtraBold)
        Text("YKS'ye $daysLeft gün kaldı", style = MaterialTheme.typography.titleLarge,
            color = c.onSurface, fontWeight = FontWeight.Bold)
        Text("Günlük akış: süreli deneme → yanlış/boş analizi → yalnızca çıkan eksiklere hedefli tekrar. Yeni konu yükünü azalt.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Son 7 gün deneme: $recentExamCount", style = MaterialTheme.typography.labelMedium,
                color = c.onSurface)
            Text("Bekleyen tekrar: $reviewAlertCount", style = MaterialTheme.typography.labelMedium,
                color = c.secondary)
        }
        DashboardPanel(modifier = Modifier.fillMaxWidth(), accent = false) {
            Text("Bugünün iki ana görevi", style = MaterialTheme.typography.labelLarge,
                color = c.onSurface, fontWeight = FontWeight.Bold)
            Text("1 · Süre tutarak tam deneme çöz ve sonucu kaydet",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            Text("2 · Yanlış/boşları sınıflandır, bekleyen tekrarları bitir",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenNewExam) { Text("Deneme ekle") }
                TextButton(onClick = { onOpenLearning("TYT", "Genel tekrar") }) {
                    Text("Yanlışları tekrar et")
                }
            }
        }
    }
}
