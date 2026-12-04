package com.deniz0706.ykstakip.ui.study

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.domain.model.StudyDay
import com.deniz0706.ykstakip.ui.components.YksCard
import com.deniz0706.ykstakip.util.XpRules

@Composable
fun DailyQuestCard(day: StudyDay?, taggedErrorCount: Int, modifier: Modifier = Modifier) {
    val appContext = LocalContext.current.applicationContext
    var reviewsToday by remember { mutableIntStateOf(0) }

    DisposableEffect(appContext) {
        val prefs = appContext.getSharedPreferences("review_xp_ledger", Context.MODE_PRIVATE)
        val refresh = {
            reviewsToday = prefs.getInt(java.time.LocalDate.now().toString(), 0) /
                XpRules.XP_PER_REVIEW
        }
        refresh()
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val questions = (day?.questionCount ?: 0).coerceAtLeast(0)
    val minutes = (day?.studyMinutes ?: 0).coerceAtLeast(0)
    val tagged = taggedErrorCount > 0
    val activity = XpRules.DayActivity(questions, minutes, tagged, reviewsToday)
    val quests = buildList {
        XpRules.QUESTION_MILESTONES.forEach {
            add(QuestProgress("${it.target} soru çöz", questions, it.target, it.xp))
        }
        XpRules.FOCUS_MILESTONES.forEach {
            add(QuestProgress(if (it.target % 60 == 0) "${it.target / 60} saat odaklan" else "${it.target} dakika odaklan",
                minutes, it.target, it.xp))
        }
        add(QuestProgress("1 yanlış nedenini etiketle", if (tagged) 1 else 0, 1, XpRules.TAGGED_ERROR_XP))
        add(QuestProgress("${XpRules.REVIEW_QUEST_TARGET} tekrar kartını bitir", reviewsToday,
            XpRules.REVIEW_QUEST_TARGET, XpRules.REVIEW_QUEST_XP))
    }
    val completed = quests.count { it.progress >= it.target }
    val allDone = XpRules.allDailyQuestsDone(activity)
    val earnedXp = XpRules.dailyQuestXp(activity)
    val maxXp = XpRules.maxDailyQuestXp()
    val colors = MaterialTheme.colorScheme

    YksCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("GÜNLÜK GÖREVLER", color = colors.secondary,
                        style = MaterialTheme.typography.labelSmall)
                    Text("$completed / ${quests.size} görev tamamlandı", color = colors.onSurface,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Text("$earnedXp / $maxXp XP", color = colors.primary,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            quests.forEach { quest ->
                val done = quest.progress >= quest.target
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (done) "✓  ${quest.title}" else quest.title,
                            color = if (done) colors.primary else colors.onSurface,
                            style = MaterialTheme.typography.bodyMedium)
                        Text("${quest.progress.coerceAtMost(quest.target)} / ${quest.target} · " +
                            if (done) "+${quest.xp} XP" else "${quest.xp} XP",
                            color = if (done) colors.primary else colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall)
                    }
                    LinearProgressIndicator(
                        progress = { (quest.progress.toFloat() / quest.target).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Text(
                if (allDone) "✓ Tüm görevler tamamlandı: +${XpRules.ALL_DAILY_BONUS_XP} XP bonus kazandın."
                else "Hepsini tamamlarsan +${XpRules.ALL_DAILY_BONUS_XP} XP bonus. Görevler günlük kayıt, hata defteri ve tekrar kartlarından hesaplanır.",
                color = if (allDone) colors.primary else colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

private data class QuestProgress(val title: String, val progress: Int, val target: Int, val xp: Int)
