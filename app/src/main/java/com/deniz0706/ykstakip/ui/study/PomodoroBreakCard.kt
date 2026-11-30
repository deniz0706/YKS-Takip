package com.deniz0706.ykstakip.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.data.PomodoroBreakRepository
import com.deniz0706.ykstakip.ui.components.YksCard
import kotlinx.coroutines.delay

/** Break phase for 25/5 and 50/10 Pomodoro cycles; persists across app restarts. */
@Composable
fun PomodoroBreakCard(date: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember(context) { PomodoroBreakRepository(context) }
    var state by remember(date) { mutableStateOf(repository.snapshot(date)) }
    var message by remember(date) { mutableStateOf<String?>(null) }
    val owner = LocalLifecycleOwner.current

    LaunchedEffect(date) {
        if (repository.finishIfElapsed(date)) {
            message = "Mola tamamlandı. Yeni odak turuna hazırsın."
        }
        state = repository.snapshot(date)
    }
    DisposableEffect(owner, date, repository) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (repository.finishIfElapsed(date)) {
                    message = "Mola tamamlandı. Yeni odak turuna hazırsın."
                }
                state = repository.snapshot(date)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(date, state.running) {
        while (state.running) {
            delay(1000L)
            val finished = repository.finishIfElapsed(date)
            state = repository.snapshot(date)
            if (finished) message = "Mola tamamlandı. Yeni odak turuna hazırsın."
        }
    }

    val colors = MaterialTheme.colorScheme
    val totalSeconds = (state.remainingMs + 999L) / 1000L
    val time = "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)

    YksCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("POMODORO MOLASI", color = colors.secondary,
                style = MaterialTheme.typography.labelSmall)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Odak turundan sonra kısa mola",
                        color = colors.onSurface, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    Text("Bugün tamamlanan mola: ${state.completedBreaks}",
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                Text(time, color = colors.onSurface,
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10).forEach { minutes ->
                    FilterChip(
                        selected = state.durationMinutes == minutes,
                        enabled = !state.running,
                        onClick = {
                            state = repository.chooseDuration(date, minutes)
                            message = null
                        },
                        label = { Text("$minutes dk mola") }
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        state = if (state.running) repository.pause(date)
                            else repository.start(date)
                        message = null
                    },
                    enabled = state.running || state.remainingMs > 0L,
                    modifier = Modifier.weight(1f)
                ) { Text(if (state.running) "Duraklat" else "Molayı başlat") }
                OutlinedButton(
                    onClick = {
                        state = repository.reset(date)
                        message = null
                    },
                    enabled = !state.running,
                    modifier = Modifier.weight(1f)
                ) { Text("Sıfırla") }
            }
            if (message != null) Text(message.orEmpty(), color = colors.primary,
                style = MaterialTheme.typography.bodySmall)
            else Text("Mola süresi çalışma dakikalarına eklenmez; tamamlanan molalar gün bazında saklanır.",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
