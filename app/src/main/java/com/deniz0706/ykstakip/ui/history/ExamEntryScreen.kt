package com.deniz0706.ykstakip.ui.history

import com.deniz0706.ykstakip.ui.theme.clayCanvas
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Surface
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.SubjectConfig
import com.deniz0706.ykstakip.domain.model.SubjectConfigs
import com.deniz0706.ykstakip.domain.model.SubjectResult
import com.deniz0706.ykstakip.data.LearningRepository
import com.deniz0706.ykstakip.domain.model.LearningOutcome
import com.deniz0706.ykstakip.util.LearningFields
import com.deniz0706.ykstakip.ui.components.YksButton
import com.deniz0706.ykstakip.ui.components.YksCard
import com.deniz0706.ykstakip.ui.theme.YksTokens
import com.deniz0706.ykstakip.ui.theme.YksText
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExamEntryScreen(
    onBack: () -> Unit,
    onSave: (Exam, (Boolean) -> Unit) -> Unit,
    initialExam: Exam? = null,
    initialType: ExamType = ExamType.TYT
) {
    val colors = MaterialTheme.colorScheme
    var isSaving by remember { mutableStateOf(false) }
    var pendingExamId by remember(initialExam?.id) { mutableStateOf(initialExam?.id) }
    val choiceColors = FilterChipDefaults.filterChipColors(
        containerColor = colors.surfaceContainerHighest,
        labelColor = colors.onSurface,
        selectedContainerColor = colors.primaryContainer,
        selectedLabelColor = colors.onPrimaryContainer
    )
    val context = LocalContext.current
    val learningRepository = remember(context) { LearningRepository(context) }
    val learningOutcomes = remember(learningRepository) { learningRepository.outcomes() }
    val wrongSelections = remember(initialExam) {
        mutableStateMapOf<String, Set<String>>().apply {
            initialExam?.let { exam ->
                val fieldKey = exam.aytField?.name ?: AytField.SAYISAL.name
                exam.subjects.forEach { subject ->
                    put("${exam.type.name}|${fieldKey}|${subject.subject}", subject.weakTopics.toSet())
                }
            }
        }
    }
    var type by remember(initialExam, initialType) { mutableStateOf(initialExam?.type ?: initialType) }
    var isBranchExam by remember(initialExam) { mutableStateOf(initialExam?.isBranchExam ?: false) }
    var branchSubject by remember(initialExam) { mutableStateOf(initialExam?.subjects?.firstOrNull()?.subject ?: "Matematik") }
    var aytField by remember(initialExam) { mutableStateOf(initialExam?.aytField ?: AytField.SAYISAL) }
    var title by remember(initialExam) { mutableStateOf(initialExam?.title.orEmpty()) }
    var publisher by remember(initialExam) { mutableStateOf(initialExam?.publisher.orEmpty()) }
    var date by remember(initialExam) { mutableStateOf(initialExam?.date ?: LocalDate.now().toString()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var notes by remember(initialExam) { mutableStateOf(initialExam?.notes.orEmpty()) }
    val answers = remember(initialExam) {
        mutableStateMapOf<String, String>().apply {
            initialExam?.subjects?.forEach { subject ->
                put(subject.subject + ":correct", subject.correct.toString())
                put(subject.subject + ":wrong", subject.wrong.toString())
            }
        }
    }
    val times = remember(initialExam) {
        mutableStateMapOf<String, String>().apply {
            initialExam?.subjects?.forEach { subject ->
                put(subject.subject, subject.timeMinutes.coerceIn(0, if (initialExam?.type == ExamType.TYT) 165 else 180).toString())
            }
        }
    }
    val expandedBreakdowns = remember(initialExam) {
        mutableStateMapOf<String, Boolean>()
    }

    val branchSubjects = SubjectConfigs.branchSubjectsFor(type, aytField)
    val totalTimeLimit = if (type == ExamType.TYT) 165 else 180
    val baseConfigs = if (type == ExamType.TYT) SubjectConfigs.subjectsFor(ExamType.TYT)
        else SubjectConfigs.subjectsFor(aytField)
    val configs = if (isBranchExam) {
        listOf(branchSubjects.firstOrNull { it.name == branchSubject } ?: branchSubjects.first())
    } else {
        baseConfigs.flatMap { parent ->
            if (expandedBreakdowns[parent.name] == true) {
                SubjectConfigs.childrenOf(parent.name, type, aytField).ifEmpty { listOf(parent) }
            } else listOf(parent)
        }
    }
    val results = configs.map { config ->
        val correct = answers["${config.name}:correct"]?.toIntOrNull() ?: 0
        val wrong = answers["${config.name}:wrong"]?.toIntOrNull() ?: 0
        val time = (times[config.name]?.toIntOrNull() ?: 0).coerceIn(0, totalTimeLimit)
        val selectionKey = "${type.name}|${aytField.name}|${config.name}"
        SubjectResult(
            subject = config.name,
            correct = correct,
            wrong = wrong,
            blank = (config.questionCount - correct - wrong).coerceAtLeast(0),
            timeMinutes = time,
            weakTopics = if (wrong > 0) wrongSelections[selectionKey]?.toList().orEmpty() else emptyList()
        )
    }
    val validScores = configs.all { config ->
        val correct = answers["${config.name}:correct"]?.toIntOrNull() ?: 0
        val wrong = answers["${config.name}:wrong"]?.toIntOrNull() ?: 0
        correct >= 0 && wrong >= 0 && correct + wrong <= config.questionCount
    }
    val validDate = runCatching { LocalDate.parse(date); true }.getOrDefault(false)
    val validTimes = results.sumOf { it.timeMinutes } <= totalTimeLimit
    val canSave = title.isNotBlank() && validDate && validScores && validTimes

    Column(
        modifier = Modifier.clayCanvas()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = YksTokens.Space.pageHorizontal, vertical = YksTokens.Space.pageVertical),
        verticalArrangement = Arrangement.spacedBy(YksTokens.Space.md)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Geri") }
            Text(if (initialExam == null) "Yeni Deneme" else "Denemeyi Düzenle", style = YksText.pageTitle, color = colors.onSurface)
        }

        YksCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Sınav bilgileri", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExamType.values().forEach { option ->
                        FilterChip(
                            selected = type == option,
                            onClick = {
                                type = option
                                val newLimit = if (option == ExamType.TYT) 165 else 180
                                times.keys.toList().forEach { key ->
                                    times[key] = (times[key]?.toIntOrNull() ?: 0).coerceAtMost(newLimit).toString()
                                }
                                if (isBranchExam) branchSubject = SubjectConfigs.branchSubjectsFor(option, aytField).first().name
                            },
                            label = { Text(option.label) },
                            colors = choiceColors
                        )
                    }
                    FilterChip(
                        selected = isBranchExam,
                        onClick = {
                            val enabling = !isBranchExam
                            isBranchExam = enabling
                            if (enabling) {
                                val available = SubjectConfigs.branchSubjectsFor(type, aytField)
                                if (available.none { it.name == branchSubject }) branchSubject = available.first().name
                            }
                        },
                        label = { Text("Branş denemesi") },
                        colors = choiceColors
                    )
                }
                if (isBranchExam) {
                    Text("Branş dersi", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        branchSubjects.forEach { option ->
                            FilterChip(
                                selected = branchSubject == option.name,
                                onClick = { branchSubject = option.name },
                                label = { Text(option.name) },
                                colors = choiceColors
                            )
                        }
                    }
                }
                if (type == ExamType.AYT) {
                    Text("Alan", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AytField.values().forEach { field ->
                            FilterChip(
                                selected = aytField == field,
                                onClick = {
                                    aytField = field
                                    if (isBranchExam) branchSubject = SubjectConfigs.branchSubjectsFor(type, field).first().name
                                },
                                label = { Text(field.label) },
                                colors = choiceColors
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Deneme adı *") }
                )
                OutlinedTextField(
                    value = publisher,
                    onValueChange = { publisher = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Yayıncı (isteğe bağlı)") }
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true },
                    singleLine = true,
                    label = { Text("Deneme tarihi") },
                    trailingIcon = { TextButton(onClick = { showDatePicker = true }) { Text("Seç") } }
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    label = { Text("Deneme notu (isteğe bağlı)") }
                )
            }
        }

        Text("Ders sonuçları", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
        if (!isBranchExam) {
            baseConfigs.filter { SubjectConfigs.childrenOf(it.name, type, aytField).isNotEmpty() }
                .forEach { parent ->
                    val expanded = expandedBreakdowns[parent.name] == true
                    FilterChip(
                        selected = expanded,
                        onClick = { expandedBreakdowns[parent.name] = !expanded },
                        label = { Text(if (expanded) "${parent.name}: alt dersler açık" else "${parent.name}: alt derslere ayır") },
                        colors = choiceColors
                    )
                }
        }
        Text(
            "Doğru ve yanlış sayılarını gir. Boş sayısı soru sayısından otomatik hesaplanır.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )

        configs.forEach { config ->
            SubjectEntryCard(
                config = config,
                correct = answers["${config.name}:correct"].orEmpty(),
                wrong = answers["${config.name}:wrong"].orEmpty(),
                time = times[config.name].orEmpty(),
                onCorrectChange = { answers["${config.name}:correct"] = it },
                onWrongChange = { answers["${config.name}:wrong"] = it },
                onTimeChange = { times[config.name] = it },
                maxTime = totalTimeLimit
            )
            if ((answers["${config.name}:wrong"]?.toIntOrNull() ?: 0) > 0) {
                val selectionKey = "${type.name}|${aytField.name}|${config.name}"
                WrongOutcomePicker(
                    subject = config.name, examType = type.name, aytField = aytField,
                    outcomes = learningOutcomes,
                    selectedIds = wrongSelections[selectionKey].orEmpty(),
                    selectedReasons = emptyMap(),
                    onSelectionChanged = { wrongSelections[selectionKey] = it },
                    onReasonChanged = { _, _ -> },
                    showReasons = false
                )
            }
        }

        if (!validTimes) {
            Text("Ders sürelerinin toplamı $totalTimeLimit dakikayı aşamaz.", color = colors.error,
                style = MaterialTheme.typography.bodySmall)
        }

        YksCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("Toplam net", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                Text(
                    text = String.format(java.util.Locale("tr", "TR"), "%.2f", results.sumOf { it.net }),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.primary
                )
                Text(
                    text = "${results.sumOf { it.correct }} doğru · ${results.sumOf { it.wrong }} yanlış · ${results.sumOf { it.blank }} boş",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }

        YksButton(
            text = when {
                isSaving -> "Kaydediliyor…"
                initialExam == null -> "Denemeyi Kaydet"
                else -> "Değişiklikleri Kaydet"
            },
            onClick = {
                if (canSave && !isSaving) {
                    isSaving = true
                    // Learning outcomes are updated by the navigation save callback only
                    // after the exam row has been committed successfully.
                    onSave(
                        Exam(
                            id = pendingExamId ?: System.currentTimeMillis().also { pendingExamId = it },
                            title = title.trim(),
                            date = date,
                            type = type,
                            aytField = if (type == ExamType.AYT) aytField else null,
                            subjects = results,
                            notes = notes.trim(),
                            publisher = publisher.trim(),
                            isBranchExam = isBranchExam
                        )
                    ) { succeeded ->
                        if (!succeeded) isSaving = false
                    }
                }
            },
            enabled = canSave && !isSaving,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(72.dp))
    }

    if (showDatePicker) {
        val initialMillis = runCatching {
            LocalDate.parse(date).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        date = java.time.Instant.ofEpochMilli(millis)
                            .atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
                    }
                    showDatePicker = false
                }) { Text("Tarihi seç") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Vazgeç") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun SubjectEntryCard(
    config: SubjectConfig,
    correct: String,
    wrong: String,
    time: String,
    onCorrectChange: (String) -> Unit,
    onWrongChange: (String) -> Unit,
    onTimeChange: (String) -> Unit,
    maxTime: Int
) {
    val colors = MaterialTheme.colorScheme
    val correctValue = correct.toIntOrNull() ?: 0
    val wrongValue = wrong.toIntOrNull() ?: 0
    val remaining = (config.questionCount - correctValue - wrongValue).coerceAtLeast(0)
    YksCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(config.name, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text("${config.questionCount} soru", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ScoreInput("Doğru", correct, onCorrectChange, Modifier.weight(1f), config.questionCount)
                ScoreInput("Yanlış", wrong, onWrongChange, Modifier.weight(1f), config.questionCount)
                Column(Modifier.weight(1f)) {
                    Text("Boş", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    Text(remaining.toString(), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Net: ${String.format(java.util.Locale("tr", "TR"), "%.2f", correctValue - wrongValue * 0.25)}", style = MaterialTheme.typography.titleSmall, color = colors.primary)
                Text("En fazla $maxTime dk", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            OutlinedTextField(
                value = time,
                onValueChange = { raw ->
                    val parsed = raw.filter(Char::isDigit).take(3).toIntOrNull()
                    onTimeChange(parsed?.coerceAtMost(maxTime)?.takeIf { it > 0 }?.toString().orEmpty())
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                label = { Text("Süre (dakika, en fazla $maxTime)") }
            )
            if (correctValue + wrongValue > config.questionCount) {
                Text("Doğru + yanlış ${config.questionCount} soruyu aşamaz.", color = colors.error, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ScoreInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxValue: Int
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            val parsed = raw.filter(Char::isDigit).take(3).toIntOrNull()
            onValueChange(parsed?.coerceAtMost(maxValue)?.takeIf { it > 0 }?.toString().orEmpty())
        },
        modifier = modifier,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        label = { Text(label) }
    )
}
