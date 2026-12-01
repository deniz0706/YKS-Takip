package com.deniz0706.ykstakip.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.data.ExamSessionRepository
import com.deniz0706.ykstakip.data.StudySessionLogRepository
import com.deniz0706.ykstakip.data.LearningRepository
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.SubjectConfigs
import com.deniz0706.ykstakip.ui.components.YksCard
import com.deniz0706.ykstakip.ui.components.YksOutlineButton
import com.deniz0706.ykstakip.ui.history.WrongOutcomePicker
import com.deniz0706.ykstakip.util.ExamSessionMath

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamModeCard(
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    timerRunning: Boolean,
    timerElapsedMs: Long,
    onTimerChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember(context) { ExamSessionRepository(context) }
    val learning = remember(context) { LearningRepository(context) }
    val outcomes = remember(learning) { learning.outcomes() }
    val studyLogs = remember(context) { StudySessionLogRepository(context) }
    var state by remember(repository) { mutableStateOf(repository.snapshot()) }
    var showDurationDialog by remember { mutableStateOf(false) }
    var hours by remember(state.durationMinutes) { mutableStateOf((state.durationMinutes / 60).toString()) }
    var minutes by remember(state.durationMinutes) { mutableStateOf((state.durationMinutes % 60).toString()) }
    var durationError by remember { mutableStateOf<String?>(null) }
    val savedScope = remember(repository) { repository.wrongOutcomeScope() }
    var aytField by remember(repository) {
        mutableStateOf(runCatching { AytField.valueOf(savedScope.substringAfter("|", "SAYISAL")) }
            .getOrDefault(AytField.SAYISAL))
    }
    var branchCurriculum by remember(repository) {
        mutableStateOf(savedScope.substringBefore("|").takeIf { it == "AYT" } ?: "TYT")
    }
    val curriculumType = when (state.examType) {
        "AYT" -> "AYT"
        "BRANŞ" -> branchCurriculum
        else -> "TYT"
    }
    var selectedSubject by remember(state.examType, aytField, branchCurriculum) {
        mutableStateOf(state.splits.lastOrNull()?.label?.substringBefore(" · "))
    }
    var paceTarget by remember(studyLogs, selectedSubject) {
        mutableStateOf(selectedSubject?.let(studyLogs::targetMinutes))
    }
    val outcomeStorageKey = selectedSubject?.let { "${curriculumType}|${aytField.name}|$it" }
    LaunchedEffect(curriculumType, aytField) {
        repository.setWrongOutcomeScope("${curriculumType}|${aytField.name}")
    }
    var wrongIds by remember(state.examType, selectedSubject, branchCurriculum, aytField) {
        mutableStateOf<Set<String>>(outcomeStorageKey?.let(repository::wrongOutcomeIds).orEmpty())
    }
    var correctIds by remember(state.examType, selectedSubject, branchCurriculum, aytField) {
        mutableStateOf(outcomeStorageKey?.let(repository::correctOutcomeIds).orEmpty())
    }
    var wrongReasons by remember(state.examType, selectedSubject, branchCurriculum, aytField) {
        mutableStateOf(outcomeStorageKey?.let(repository::wrongOutcomeReasons).orEmpty())
    }
    LaunchedEffect(timerElapsedMs) {
        if (timerElapsedMs == 0L) {
            wrongIds = outcomeStorageKey?.let(repository::wrongOutcomeIds).orEmpty()
            correctIds = outcomeStorageKey?.let(repository::correctOutcomeIds).orEmpty()
            wrongReasons = outcomeStorageKey?.let(repository::wrongOutcomeReasons).orEmpty()
        }
    }
    val colors = MaterialTheme.colorScheme
    val subjects = when (curriculumType) {
        "TYT" -> listOf("Türkçe", "Sosyal Bilimler", "Matematik", "Fen Bilimleri")
        else -> SubjectConfigs.subjectsFor(aytField).map { it.name }
    }
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = colors.surfaceContainerHighest,
        labelColor = colors.onSurface,
        selectedContainerColor = colors.primaryContainer,
        selectedLabelColor = colors.onPrimaryContainer
    )

    val content: @Composable () -> Unit = {
        Text("ÇALIŞMA MODU", color = colors.secondary,
            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("TYT", "AYT", "BRANŞ").forEach { type ->
                FilterChip(
                    selected = state.examType == type,
                    onClick = {
                        state = repository.configure(type)
                        selectedSubject = null
                        wrongIds = emptySet()
                        correctIds = emptySet()
                        wrongReasons = emptyMap()
                        onTimerChanged()
                    },
                    enabled = !timerRunning && timerElapsedMs == 0L,
                    label = { Text(type) }, colors = chipColors,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (state.examType == "BRANŞ") {
            Text("BRANŞIN MÜFREDATI", color = colors.secondary,
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("TYT", "AYT").forEach { type ->
                    FilterChip(
                        selected = branchCurriculum == type,
                        onClick = {
                            branchCurriculum = type; selectedSubject = null; wrongIds = emptySet(); correctIds = emptySet(); wrongReasons = emptyMap()
                        },
                        enabled = !timerRunning && timerElapsedMs == 0L,
                        label = { Text(type) }, colors = chipColors,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        if (curriculumType == "AYT") {
            Text("AYT ALANI", color = colors.secondary, style = MaterialTheme.typography.labelSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    AytField.SAYISAL to "Sayısal",
                    AytField.ESIT_AGIRLIK to "Eşit Ağırlık",
                    AytField.SOZEL to "Sözel"
                ).forEach { (field, label) ->
                    FilterChip(
                        selected = aytField == field,
                        onClick = {
                            aytField = field; selectedSubject = null; wrongIds = emptySet(); correctIds = emptySet(); wrongReasons = emptyMap()
                        },
                        enabled = !timerRunning && timerElapsedMs == 0L,
                        label = { Text(label) }, colors = chipColors
                    )
                }
            }
        }

        Text("BRANŞ SEÇ", color = colors.secondary,
            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            subjects.forEach { subject ->
                FilterChip(
                    selected = selectedSubject == subject,
                    onClick = {
                        repository.setWrongOutcomeScope("${curriculumType}|${aytField.name}")
                        selectedSubject = subject
                        val key = "${curriculumType}|${aytField.name}|$subject"
                        wrongIds = repository.wrongOutcomeIds(key)
                        correctIds = repository.correctOutcomeIds(key)
                        wrongReasons = repository.wrongOutcomeReasons(key)
                        state = repository.recordSplit(subject)
                        paceTarget = studyLogs.targetMinutes(subject)
                    },
                    enabled = timerElapsedMs == 0L || timerRunning,
                    label = { Text(subject) }, colors = chipColors
                )
            }
        }

        if (state.examType == "BRANŞ") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Branş hedefi · ${paceTarget?.let { "$it dk" } ?: "henüz yok"}",
                        style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                    Text("İhtiyaca göre süreyi kademeli azalt.", style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant)
                }
                YksOutlineButton(
                    text = "−5 dk",
                    enabled = paceTarget != null && paceTarget!! > 1,
                    onClick = {
                        selectedSubject?.let { paceTarget = studyLogs.reduceTarget(it, 5) }
                    },
                    modifier = Modifier.weight(0.38f)
                )
            }
            YksOutlineButton(
                text = "Süre · ${state.durationMinutes} dakika  /  Değiştir",
                onClick = {
                    hours = (state.durationMinutes / 60).toString()
                    minutes = (state.durationMinutes % 60).toString()
                    durationError = null
                    showDurationDialog = true
                },
                enabled = !timerRunning && timerElapsedMs == 0L,
                modifier = Modifier.fillMaxWidth()
            )
            YksOutlineButton(
                text = "Hedef süreyi zamanlayıcıya uygula",
                onClick = {
                    val target = paceTarget ?: return@YksOutlineButton
                    state = repository.configure("BRANŞ", target)
                    selectedSubject?.let { state = repository.recordSplit(it) }
                    onTimerChanged()
                },
                enabled = paceTarget != null && !timerRunning && timerElapsedMs == 0L,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                if (state.examType == "TYT") "TYT sınav süresi · 165 dakika"
                else "AYT sınav süresi · 180 dakika",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium
            )
        }

        if (selectedSubject != null) {
            Spacer(Modifier.height(3.dp))
            if (state.examType == "BRANŞ") {
            Text("DOĞRU YAPTIĞIN KAZANIMLAR", color = colors.secondary,
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            WrongOutcomePicker(
                subject = selectedSubject!!,
                examType = curriculumType,
                aytField = aytField,
                outcomes = outcomes,
                selectedIds = correctIds,
                selectedReasons = emptyMap(),
                onSelectionChanged = { selected ->
                    val key = "${curriculumType}|${aytField.name}|${selectedSubject}"
                    correctIds = selected
                    val remainingWrong = wrongIds - selected
                    wrongIds = remainingWrong
                    repository.setCorrectOutcomeIds(key, selected)
                    repository.setWrongOutcomeIds(key, remainingWrong)
                    wrongReasons = wrongReasons.filterKeys { it !in selected }
                    selected.forEach { repository.setWrongOutcomeReason(key, it, "BILGI") }
                },
                onReasonChanged = { _, _ -> },
                selectionTitle = "Doğru kazanımları seç",
                dialogTitle = "$selectedSubject · Doğru kazanımlar",
                showReasons = false
            )
            Text("Doğru kazanımlar sonuç özetinde gösterilir; tekrar listene eklenmez.",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
            Text("YANLIŞ YAPTIĞIN KAZANIMLAR", color = colors.secondary,
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            WrongOutcomePicker(
                subject = selectedSubject!!,
                examType = curriculumType,
                aytField = aytField,
                outcomes = outcomes,
                selectedIds = wrongIds,
                selectedReasons = wrongReasons,
                onSelectionChanged = { selected ->
                    val key = "${curriculumType}|${aytField.name}|${selectedSubject}"
                    wrongIds = selected
                    val remainingCorrect = correctIds - selected
                    correctIds = remainingCorrect
                    repository.setCorrectOutcomeIds(key, remainingCorrect)
                    wrongReasons = wrongReasons.filterKeys { it in selected } +
                        selected.filterNot { it in wrongReasons }.associateWith { "BILGI" }
                    repository.setWrongOutcomeIds(key, selected)
                    wrongReasons.forEach { (id, reason) -> repository.setWrongOutcomeReason(key, id, reason) }
                },
                onReasonChanged = { id, reason ->
                    wrongReasons = wrongReasons + (id to reason)
                    selectedSubject?.let { subject ->
                        repository.setWrongOutcomeReason("${curriculumType}|${aytField.name}|$subject", id, reason)
                    }
                }
            )
            Text("Bilgi eksikliği tekrar planına eklenir; dikkat hatası aynı kazanımda ikinci kez işaretlenince eklenir.",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }

        if (state.splits.isNotEmpty()) {
            Text("SON BRANŞ: ${state.splits.last().label} · ${ExamSessionMath.formatClock(state.splits.last().elapsedMs / 1000L)}",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
    }

    if (embedded) Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    else YksCard(modifier = modifier, highlighted = true) { content() }

    if (showDurationDialog) {
        AlertDialog(
            onDismissRequest = { showDurationDialog = false },
            title = { Text("Branş süresi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1 dakika ile 10 saat arasında hedef belirle.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(hours, { hours = it.filter(Char::isDigit).take(2); durationError = null },
                            label = { Text("Saat") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f))
                        OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(2); durationError = null },
                            label = { Text("Dakika") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f))
                    }
                    if (durationError != null) Text(durationError.orEmpty(), color = colors.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val h = hours.toIntOrNull()
                    val m = minutes.toIntOrNull()
                    val total = if (h != null && m != null) h * 60 + m else 0
                    if (h == null || m == null || h !in 0..10 || m !in 0..59 ||
                        total !in ExamSessionMath.MIN_DURATION_MINUTES..ExamSessionMath.MAX_DURATION_MINUTES) {
                        durationError = "1–600 dakika arasında geçerli bir süre gir."
                    } else {
                        state = repository.configure("BRANŞ", total)
                        selectedSubject?.let { state = repository.recordSplit(it) }
                        onTimerChanged()
                        showDurationDialog = false
                    }
                }) { Text("Uygula") }
            },
            dismissButton = { TextButton(onClick = { showDurationDialog = false }) { Text("Vazgeç") } }
        )
    }
}
