package com.deniz0706.ykstakip.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.data.DailyCheckInRepository
import com.deniz0706.ykstakip.ui.components.YksCard

/** Small, date-scoped self-check saved locally for later productivity analysis. */
@Composable
fun DailyCheckInCard(date: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember(context) { DailyCheckInRepository(context) }
    var checkIn by remember(date) { mutableStateOf(repository.get(date)) }
    val colors = MaterialTheme.colorScheme

    YksCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("GÜNLÜK MİNİ DEĞERLENDİRME",
                color = colors.secondary, style = MaterialTheme.typography.labelSmall)
            Text("Bugün kendini nasıl hissediyorsun?",
                color = colors.onSurface, style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Enerji", color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { score ->
                        FilterChip(
                            selected = checkIn.energy == score,
                            onClick = {
                                repository.saveEnergy(date, score)
                                checkIn = repository.get(date)
                            },
                            label = { Text(score.toString()) }
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Odak", color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { score ->
                        FilterChip(
                            selected = checkIn.focus == score,
                            onClick = {
                                repository.saveFocus(date, score)
                                checkIn = repository.get(date)
                            },
                            label = { Text(score.toString()) }
                        )
                    }
                }
            }
            Text(
                text = "1 = çok düşük · 5 = çok iyi · Kayıt cihazında saklanır.",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
