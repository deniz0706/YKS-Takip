package com.deniz0706.ykstakip.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deniz0706.ykstakip.ui.components.DashboardRing
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.ui.theme.clayCanvas
import com.deniz0706.ykstakip.ui.theme.clayRaised
import com.deniz0706.ykstakip.ui.theme.clayInset
import com.deniz0706.ykstakip.ui.theme.YksMotion
import com.deniz0706.ykstakip.ui.theme.YksTokens
import com.deniz0706.ykstakip.util.Fmt

/** Premium home dashboard for YKS Takip 4.0. */
@Composable
fun PremiumHomeDashboard(
    exams: List<Exam>,
    onOpenLearning: (String, String) -> Unit,
    aiCoachAdvice: String = "",
    aiCoachDate: String = "",
    reviewAlertCount: Int = 0,
    learningDoneCount: Int = 0,
    learningTotalCount: Int = 0,
    daysLeft: Long? = null,
    todayQuestions: Int = 0,
    dailyGoal: Int? = null,
    targetTyt: Float? = null,
    targetAyt: Float? = null,
    daysLeftAyt: Long? = null
) {
    val c = MaterialTheme.colorScheme
    var type by remember { mutableStateOf(ExamType.TYT) }

    val all = remember(exams, type) {
        exams.filter { it.type == type }.sortedBy { it.date }
    }
    val latest = all.lastOrNull()?.totalNet
    val previous = all.getOrNull(all.lastIndex - 1)?.totalNet
    val change = if (latest != null && previous != null) latest - previous else null
    val goal = if (type == ExamType.TYT) targetTyt else targetAyt
    val countdown = if (type == ExamType.TYT) daysLeft else daysLeftAyt
 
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
            verticalArrangement = Arrangement.spacedBy(YksTokens.Space.section)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PremiumHeader(
                    countdown = countdown,
                    type = type,
                    onTypeChange = { type = ExamType.valueOf(it) }
                )
            }
            item {
                PremiumNetCard(
                    latest = latest,
                    change = change,
                    goal = goal,
                    type = type
                )
            }
            item {
                PremiumTodayCard(
                    todayQuestions = todayQuestions,
                    dailyGoal = dailyGoal
                )
            }
             if (reviewAlertCount > 0 || aiCoachAdvice.isNotBlank()) {
                item {
                    PremiumNextStepsCard(
                        reviewAlertCount = reviewAlertCount,
                        learningDoneCount = learningDoneCount,
                        learningTotalCount = learningTotalCount,
                        aiCoachAdvice = aiCoachAdvice,
                        aiCoachDate = aiCoachDate,
                        onOpenLearning = onOpenLearning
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
private fun PremiumHeader(
    countdown: Long?,
    type: ExamType,
    onTypeChange: (String) -> Unit
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "YKS Takip",
                    style = MaterialTheme.typography.headlineMedium,
                    color = c.onSurface
                )
                Text(
                    text = "Sınav hazırlık kokpitin",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant
                )
            }
            if (countdown != null && countdown >= 0) {
                CountdownBox(countdown = countdown)
            }
        }
        ExamTypeToggle(
            type = type,
            onTypeChange = onTypeChange
        )
    }
}

@Composable
private fun CountdownBox(countdown: Long) {
    val c = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .clip(RoundedCornerShape(YksTokens.Shape.input))
            .clayRaised(shape = RoundedCornerShape(YksTokens.Shape.input), depth = 8.dp, tint = c.surfaceContainer)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$countdown",
                style = MaterialTheme.typography.headlineMedium,
                color = c.onSurface
            )
            Text(
                text = "gün kaldı",
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExamTypeToggle(
    type: ExamType,
    onTypeChange: (String) -> Unit
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("TYT", "AYT").forEach { t ->
            val active = type.label == t
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(YksTokens.Shape.control))
                    .then(
                        if (active) Modifier.clayRaised(
                            shape = RoundedCornerShape(YksTokens.Shape.control),
                            depth = 7.dp,
                            tint = c.primary
                        ) else Modifier.clayInset(shape = RoundedCornerShape(YksTokens.Shape.control))
                    )
                    .clickable { onTypeChange(t) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = t,
                    color = if (active) c.onPrimary else c.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun PremiumNetCard(
    latest: Double?,
    change: Double?,
    goal: Float?,
    type: ExamType
) {
    val c = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 7.dp),
        shape = RoundedCornerShape(YksTokens.Shape.panel),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(YksTokens.Space.cardContent)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${type.name} Net Özeti",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.onSurfaceVariant
                )
                goal?.let { g ->
                    Text(
                        text = "Hedef: $g",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.primary
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = latest ?: 0.0,
                        transitionSpec = { fadeIn(tween(YksMotion.standardMs)) togetherWith fadeOut(tween(YksMotion.quickMs)) },
                        label = "hero-net"
                    ) { value ->
                        Text(
                            text = Fmt.net(value),
                            style = MaterialTheme.typography.displayLarge,
                            color = c.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (change != null) {
                        Text(
                            text = if (change >= 0) "↗ ${Fmt.netWithSign(change)} net" else "↘ ${Fmt.netWithSign(change)} net",
                            color = if (change >= 0) c.primary else MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text("İlk denemeni ekle", color = c.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
                DashboardRing(
                    fraction = if (goal != null && goal > 0f) ((latest ?: 0.0) / goal).toFloat() else 0f,
                    center = latest?.let { Fmt.net(it) } ?: "—",
                    caption = if (goal != null) "net" else "başlangıç",
                    diameter = 112.dp
                )
            }
        }
    }
}

@Composable
private fun PremiumTodayCard(
    todayQuestions: Int,
    dailyGoal: Int?
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(YksTokens.Shape.panel))
            .clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 9.dp,
                tint = c.surfaceContainer)
            .padding(YksTokens.Space.cardContent),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DailyGoalRing(
            questions = todayQuestions,
            goal = dailyGoal
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Bugünkü ilerleme",
                style = MaterialTheme.typography.labelLarge,
                color = c.onSurface
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = if (dailyGoal != null && dailyGoal > 0) "$todayQuestions / $dailyGoal soru" else "$todayQuestions soru",
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant
            )
            if (dailyGoal == null || dailyGoal <= 0) {
                Text(
                    text = "Hedef ayarlanmadı",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant
                )
            }
        }
     }
}

@Composable
private fun DailyGoalRing(
    questions: Int,
    goal: Int?
) {
    val progress = if (goal != null && goal > 0) {
        (questions.coerceAtLeast(0).toFloat() / goal.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    DashboardRing(
        fraction = progress,
        center = if (goal != null && goal > 0) "${(progress * 100).toInt()}%" else "—",
        caption = "HEDEF",
        diameter = 88.dp
    )
}

@Composable
private fun PremiumStatColumn(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(YksTokens.Shape.panel))
            .background(c.surfaceContainer)
            .padding(YksTokens.Space.cardContent)
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = value, style = MaterialTheme.typography.headlineMedium, color = c.onSurface)
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

@Composable
private fun PremiumActionColumn(
    label: String,
    actionText: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(YksTokens.Shape.panel))
            .background(c.surfaceContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = actionText,
                style = MaterialTheme.typography.bodySmall,
                color = accent
            )
        }
    }
}

@Composable
private fun PremiumNextStepsCard(
    reviewAlertCount: Int,
    learningDoneCount: Int,
    learningTotalCount: Int,
    aiCoachAdvice: String,
    aiCoachDate: String,
    onOpenLearning: (String, String) -> Unit
) {
    val c = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 7.dp),
        shape = RoundedCornerShape(YksTokens.Shape.panel),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(YksTokens.Space.cardContent)
        ) {
            Text(
                text = "Sıradaki Adımlar",
                style = MaterialTheme.typography.labelLarge,
                color = c.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (reviewAlertCount > 0) {
                PremiumActionRowItem(
                    glyph = "↻",
                    title = "Tekrar önerileri ($reviewAlertCount)",
                    subtitle = "$learningDoneCount/$learningTotalCount kazanım tamamlandı",
                    accent = c.secondary,
                    onClick = { onOpenLearning("TYT", "") }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (aiCoachAdvice.isNotBlank()) {
                Text(
                    text = aiCoachAdvice,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (aiCoachAdvice.isNotBlank() && aiCoachDate.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Son değerlendirme · $aiCoachDate",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PremiumActionRowItem(
    glyph: String,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(YksTokens.Shape.control))
            .background(c.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = glyph, style = MaterialTheme.typography.titleLarge, color = accent)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurface,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
                lineHeight = 18.sp
            )
        }
    }
}

