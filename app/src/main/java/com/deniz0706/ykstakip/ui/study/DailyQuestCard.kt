package com.deniz0706.ykstakip.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.domain.model.StudyDay
import com.deniz0706.ykstakip.ui.components.YksCard

/** Offline daily quests derived from the existing study journal and error notebook. */
@Composable
fun DailyQuestCard(
    day: StudyDay?,
    taggedErrorCount: Int,
    modifier: Modifier = Modifier
) {
    val questions = (day?.questionCount ?: 0).coerceAtLeast(0)
    val minutes = (day?.studyMinutes ?: 0).coerceAtLeast(0)
    val tagged = taggedErrorCount.coerceAtLeast(0)
    val quests = listOf(
        QuestProgress("40 soru çöz", questions, 40),
        QuestProgress("30 dakika odaklan", minutes, 30),
        QuestProgress("1 yanlış nedenini etiketle", if (tagged > 0) 1 else 0, 1)
    )
    val completed = quests.count { it.progress >= it.target }
    val colors = MaterialTheme.colorScheme

    YksCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("GÜNLÜK GÖREVLER", color = colors.secondary,
                        style = MaterialTheme.typography.labelSmall)
                    Text("$completed / ${quests.size} görev tamamlandı",
                        color = colors.onSurface, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                }
                Text("BUGÜN", color = colors.primary,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            quests.forEach { quest ->
                val done = quest.progress >= quest.target
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (done) "✓  ${quest.title}" else quest.title,
                            color = if (done) colors.primary else colors.onSurface,
                            style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${quest.progress.coerceAtMost(quest.target)} / ${quest.target} · ${if (done) "+20 XP" else "20 XP"}",
                            color = if (done) colors.primary else colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (quest.progress.toFloat() / quest.target).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Text("Her tamamlanan görev +20 XP kazandırır. Görevler bugünkü günlük ve hata defteri verilerinden hesaplanır.",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private data class QuestProgress(val title: String, val progress: Int, val target: Int)
