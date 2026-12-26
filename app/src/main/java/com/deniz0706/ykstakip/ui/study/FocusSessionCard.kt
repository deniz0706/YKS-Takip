package com.deniz0706.ykstakip.ui.study

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.deniz0706.ykstakip.data.FocusSessionRepository
import com.deniz0706.ykstakip.data.ExamSessionRepository
import com.deniz0706.ykstakip.data.LearningRepository
import com.deniz0706.ykstakip.ui.history.WrongOutcomePicker
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.SubjectResult
import com.deniz0706.ykstakip.domain.model.SubjectConfigs
import com.deniz0706.ykstakip.ui.components.YksCard
import com.deniz0706.ykstakip.ui.components.DashboardRing
import com.deniz0706.ykstakip.ui.components.YksButton
import com.deniz0706.ykstakip.ui.components.YksOutlineButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Counts real elapsed time, not composition frames. Persists start/pause state in
 * SharedPreferences so moving to another screen does not discard a focus session.
 * The countdown only recomposes this widget once per second, never the whole journal.
 */
@Composable
fun FocusSessionCard(onSaved: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val store = remember(context) { FocusSessionRepository(context) }
    val examStore = remember(context) { ExamSessionRepository(context) }
    val learningRepository = remember(context) { LearningRepository(context) }
    val learningOutcomes = remember(learningRepository) { learningRepository.outcomes() }
    val breakStore = remember(context) { com.deniz0706.ykstakip.data.PomodoroBreakRepository(context) }
    var examState by remember(examStore) { mutableStateOf(examStore.snapshot()) }
    var state by remember(store) { mutableStateOf(store.snapshot()) }
    var message by remember { mutableStateOf<String?>(null) }
    var savedSuccessfully by remember { mutableStateOf(false) }
    var showBranchResultDialog by remember { mutableStateOf(false) }
    var showFullExamResultDialog by remember { mutableStateOf(false) }
    var fullResultError by remember { mutableStateOf<String?>(null) }
    var fullResultSaving by remember { mutableStateOf(false) }
    var pendingSaveInProgress by remember { mutableStateOf(false) }
    val fullCorrect = remember { mutableStateMapOf<String, String>() }
    val fullWrong = remember { mutableStateMapOf<String, String>() }
    val fullExpandedBreakdowns = remember { mutableStateMapOf<String, Boolean>() }
    var branchResultHandled by remember { mutableStateOf(false) }
    var branchCorrect by remember { mutableStateOf("") }
    var branchWrong by remember { mutableStateOf("") }
    var branchResultError by remember { mutableStateOf<String?>(null) }
    var branchResultSaving by remember { mutableStateOf(false) }
    var customDurationDialog by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var manualTimeDialog by remember { mutableStateOf(false) }
    var showExamTimer by remember { mutableStateOf(examStore.hasPendingSave()) }
    var autoBreakArmed by remember { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, store) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) state = store.snapshot()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.running, state.stopwatch, state.elapsedMs == 0L) {
        com.deniz0706.ykstakip.widget.StudySummaryWidgetProvider.updateAll(context)
    }

    LaunchedEffect(state.running) {
        while (state.running) {
            delay(1000L)
            state = store.snapshot()
        }
    }

    LaunchedEffect(state.completed, showExamTimer, examState.examType) {
        if (!state.completed) {
            branchResultHandled = false
            showBranchResultDialog = false
            if (state.elapsedMs == 0L) { fullCorrect.clear(); fullWrong.clear() }
        } else if (showExamTimer && examState.examType == "BRANŞ" && !branchResultHandled) {
            val scope = examStore.wrongOutcomeScope()
            val curriculum = scope.substringBefore("|")
            val subject = examState.splits.lastOrNull()?.label?.substringBefore(" · ")
                ?.takeIf { it.isNotBlank() && it != "Genel Çalışma" } ?: "Matematik"
            val type = if (curriculum == "AYT") ExamType.AYT else ExamType.TYT
            val field = runCatching { AytField.valueOf(scope.substringAfter("|", "SAYISAL")) }
                .getOrDefault(AytField.SAYISAL)
            branchCorrect = ""
            branchWrong = ""
            branchResultError = null
            branchResultHandled = true
            showBranchResultDialog = true
        } else if (showExamTimer && examState.examType != "BRANŞ" && !showFullExamResultDialog) {
            fullResultError = null
            showFullExamResultDialog = true
        }
    }

    LaunchedEffect(state.completed, autoBreakArmed, showExamTimer) {
        if (state.completed && autoBreakArmed && !showExamTimer && !state.stopwatch) {
            val date = java.time.LocalDate.now().toString()
            val breakMinutes = if (state.durationMinutes == 50) 10 else 5
            val currentBreak = breakStore.snapshot(date)
            if (!currentBreak.running) {
                if (currentBreak.durationMinutes != breakMinutes) {
                    breakStore.chooseDuration(date, breakMinutes)
                }
                breakStore.start(date)
                message = "Odak turu tamamlandı. $breakMinutes dakikalık mola otomatik başladı."
            }
            autoBreakArmed = false
        }
    }

    val colors = MaterialTheme.colorScheme
    val choiceColors = FilterChipDefaults.filterChipColors(
        containerColor = colors.surfaceContainerHighest,
        labelColor = colors.onSurface,
        selectedContainerColor = colors.primaryContainer,
        selectedLabelColor = colors.onPrimaryContainer
    )
    val seconds = if (state.stopwatch) state.elapsedMs / 1000L
        else (state.remainingMs + 999L) / 1000L
    val timeText = if (state.stopwatch || seconds >= 3600L) {
        "%02d:%02d:%02d".format(seconds / 3600L, (seconds / 60L) % 60L, seconds % 60L)
    } else "%02d:%02d".format(seconds / 60L, seconds % 60L)
    val progress = if (state.stopwatch) 0f
        else state.elapsedMs.toFloat() / state.totalMs.coerceAtLeast(1L)
    val canChangeDuration = state.elapsedMs == 0L && !state.running

    YksCard(modifier = modifier, highlighted = true) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !showExamTimer,
                enabled = !examStore.hasPendingSave() && !store.hasPendingDailySaveOperation(), onClick = {
                state = store.snapshot()
                showExamTimer = false
                autoBreakArmed = state.elapsedMs > 0L && !state.completed && !state.stopwatch
            }, label = { Text("Odak") }, colors = choiceColors, modifier = Modifier.weight(1f))
            FilterChip(selected = showExamTimer,
                enabled = !examStore.hasPendingSave() && !store.hasPendingDailySaveOperation(), onClick = {
                examState = examStore.snapshot()
                state = store.snapshot()
                if (!state.running && state.elapsedMs == 0L &&
                    (state.stopwatch || state.durationMinutes != examState.durationMinutes)) {
                    examState = examStore.configure(examState.examType)
                    state = store.snapshot()
                }
                autoBreakArmed = false
                showExamTimer = true
            }, label = { Text("Sınav / Branş") }, colors = choiceColors, modifier = Modifier.weight(1f))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (showExamTimer) "${examState.examType} ZAMANLAYICISI" else "ODAK SEANSI",
                    color = colors.secondary, style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.2.sp)
                Spacer(Modifier.height(7.dp))
                Text(if (showExamTimer) "Tek sayaç. Aynı çalışma günlüğü."
                    else "Dikkatini tek noktaya topla",
                    color = colors.onSurface, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(when {
                    state.completed -> "Süre doldu."
                    state.limitReached -> "Günlük çalışma sınırına ulaşıldı."
                    showExamTimer && (state.running || state.elapsedMs > 0L) &&
                        (state.stopwatch || state.durationMinutes != examState.durationMinutes) ->
                        "Açık oturumun ayarı korunuyor."
                    state.running && showExamTimer -> "Sınav sayacı çalışıyor."
                    state.running && state.stopwatch -> "Kronometre çalışıyor."
                    state.running -> "Geri sayım çalışıyor."
                    state.elapsedMs > 0L -> "Duraklatıldı."
                    showExamTimer -> "Sınav türünü ve branşı seç."
                    state.stopwatch -> "Süresiz kronometre."
                    else -> "Süreyi seç ve başlat."
                }, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(8.dp))
            DashboardRing(progress.coerceIn(0f, 1f), timeText,
                caption = if (state.stopwatch) "geçen"
                    else if (state.completed) "bitti" else "kalan",
                diameter = if (state.stopwatch || seconds >= 3600L) 122.dp else 104.dp)
        }

        if (showExamTimer) {
            ExamModeCard(embedded = true, timerRunning = state.running, timerElapsedMs = state.elapsedMs, onTimerChanged = {
                state = store.snapshot()
                examState = examStore.snapshot()
                message = null
            })
        } else {
            Spacer(Modifier.height(15.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !state.stopwatch, onClick = {
                    state = store.chooseDuration(state.durationMinutes); message = null
                }, enabled = canChangeDuration, label = { Text("Geri sayım") }, colors = choiceColors,
                    modifier = Modifier.weight(1f))
                FilterChip(selected = state.stopwatch, onClick = {
                    state = store.chooseStopwatch(); message = null
                }, enabled = canChangeDuration, label = { Text("Kronometre") }, colors = choiceColors,
                    modifier = Modifier.weight(1f))
            }
            if (!state.stopwatch) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(25, 50, 60, 120).forEach { duration ->
                        FilterChip(selected = duration == state.durationMinutes,
                            enabled = canChangeDuration,
                            onClick = { state = store.chooseDuration(duration); message = null },
                            label = { Text("$duration dk") }, colors = choiceColors, modifier = Modifier.weight(1f))
                    }
                }
                YksOutlineButton(
                    text = "Özel geri sayım süresi · ${state.durationMinutes} dk",
                    onClick = { customDurationDialog = true },
                    enabled = canChangeDuration,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text("Süresiz sayaç; durdurana kadar çalışır.",
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YksButton(
                text = if (state.running) "Ⅱ Duraklat"
                    else if (state.elapsedMs > 0L) "Devam et" else "Başlat",
                onClick = {
                    if (state.running) {
                        if (showExamTimer) examStore.pause() else store.pause()
                    } else {
                        autoBreakArmed = !showExamTimer && !state.stopwatch
                        if (showExamTimer) examStore.start() else store.start()
                    }
                    state = store.snapshot()
                    examState = examStore.snapshot()
                    message = null; savedSuccessfully = false
                },
                enabled = !state.completed && !state.limitReached &&
                    !examStore.hasPendingSave() && !store.hasPendingDailySaveOperation(),
                modifier = Modifier.weight(1f),
                fullWidth = false
            )
            YksOutlineButton(
                text = "✓ Kaydet",
                onClick = {
                    if (examStore.hasPendingSave()) {
                        if (pendingSaveInProgress) return@YksOutlineButton
                        pendingSaveInProgress = true
                        coroutineScope.launch {
                            val retryResult = examStore.resumePendingSave()
                            examState = examStore.snapshot()
                            state = store.snapshot()
                            when (retryResult) {
                                is FocusSessionRepository.SaveResult.Saved -> {
                                    onSaved()
                                    savedSuccessfully = true
                                    message = "Bekleyen sınav kaydı tamamlandı."
                                }
                                FocusSessionRepository.SaveResult.DailyLimit -> {
                                    onSaved()
                                    savedSuccessfully = false
                                    message = "Sınav kaydı korundu; soru sayısı bir kez işlendi. Süre günlük sınıra takıldı, yarın tekrar deneyebilirsin."
                                }
                                FocusSessionRepository.SaveResult.NoTime -> {
                                    onSaved()
                                    savedSuccessfully = false
                                    message = "Sınav kaydı korundu; bekleyen süre için kayıt bulunamadı."
                                }
                                FocusSessionRepository.SaveResult.JournalError -> {
                                    onSaved()
                                    savedSuccessfully = false
                                    message = "Bekleyen kayıt tamamlanamadı. Aynı sınav kimliği korunuyor; tekrar deneyebilirsin."
                                }
                            }
                            pendingSaveInProgress = false
                        }
                        return@YksOutlineButton
                    }
                    // A branch session must collect its result before the session is
                    // written to the daily log, whether it ended naturally or early.
                    if (showExamTimer && examState.examType != "BRANŞ") {
                        fullResultError = null
                        showFullExamResultDialog = true
                        return@YksOutlineButton
                    }
                    if (showExamTimer && examState.examType == "BRANŞ") {
                        val scope = examStore.wrongOutcomeScope()
                        val curriculum = scope.substringBefore("|")
                        val subject = examState.splits.lastOrNull()?.label?.substringBefore(" · ")
                            ?.takeIf { it.isNotBlank() && it != "Genel Çalışma" } ?: "Matematik"
                        val type = if (curriculum == "AYT") ExamType.AYT else ExamType.TYT
                        val field = runCatching { AytField.valueOf(scope.substringAfter("|", "SAYISAL")) }
                            .getOrDefault(AytField.SAYISAL)
                        branchCorrect = ""
                        branchWrong = ""
                        branchResultError = null
                        branchResultHandled = true
                        showBranchResultDialog = true
                        return@YksOutlineButton
                    }
                    val result = examStore.saveToToday()
                    examState = examStore.snapshot()
                    state = store.snapshot()
                    when (result) {
                        is FocusSessionRepository.SaveResult.Saved -> {
                            onSaved(); savedSuccessfully = true
                            message = when {
                                result.loggedMinutes > 0 && result.carriedSeconds > 0 ->
                                    "${result.loggedMinutes} dk günlüğe eklendi; ${result.carriedSeconds} sn sonraki seansa taşındı."
                                result.loggedMinutes > 0 ->
                                    "${result.loggedMinutes} dk bugünkü çalışma günlüğüne eklendi."
                                else -> "Kalan ${result.carriedSeconds} sn kaydedildi; sonraki seansa eklenecek."
                            }
                        }
                        FocusSessionRepository.SaveResult.NoTime -> {
                            savedSuccessfully = false; message = "Önce sayacı başlat."
                        }
                        FocusSessionRepository.SaveResult.DailyLimit -> {
                            savedSuccessfully = false; message = "Günlük çalışma süresi 1440 dakikayı aşamaz."
                        }
                        FocusSessionRepository.SaveResult.JournalError -> {
                            savedSuccessfully = false; message = "Günlük çalışma geçmişi okunamadı veya kaydedilemedi."
                        }
                    }
                },
                enabled = !state.running && !pendingSaveInProgress && (state.elapsedMs > 0L || examStore.hasPendingSave()),
                modifier = Modifier.weight(1f)
            )
        }
        if (showExamTimer && examState.examType != "BRANŞ" && state.elapsedMs > 0L && !showFullExamResultDialog) {
            YksOutlineButton(
                text = "Sınav sonucunu gir",
                onClick = { fullResultError = null; showFullExamResultDialog = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (showExamTimer && examState.examType == "BRANŞ" && state.elapsedMs > 0L && !showBranchResultDialog) {
            YksOutlineButton(
                text = "Branş sonucunu gir",
                onClick = { showBranchResultDialog = true; branchResultHandled = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (state.elapsedMs > 0L) {
            if (confirmReset) {
                AlertDialog(
                    onDismissRequest = { confirmReset = false },
                    title = { Text("Seans sıfırlansın mı?") },
                    text = { Text("Kaydedilmemiş süre ve seans notları silinecek.") },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmReset = false
                            if (examStore.hasPendingSave() || store.hasPendingDailySaveOperation()) {
                                message = "Bekleyen kayıt var. Önce Kaydet ile tekrar dene."
                            } else {
                                examStore.reset()
                                state = store.snapshot()
                                examState = examStore.snapshot()
                                message = null
                            }
                            savedSuccessfully = false
                        }) { Text("Sıfırla") }
                    },
                    dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Vazgeç") } }
                )
            }
            TextButton(onClick = { confirmReset = true }, modifier = Modifier.align(Alignment.End)) {
                Text("Seansı sıfırla", color = colors.error,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        YksOutlineButton(
            text = "+ Bugüne elle çalışma süresi ekle",
            onClick = { manualTimeDialog = true },
            modifier = Modifier.fillMaxWidth()
        )
        if (store.hasPendingDailySaveOperation()) {
            Text(
                "Günlük sınır nedeniyle bekleyen kayıt var. Yeni seans başlatmadan önce Kaydet ile tekrar dene.",
                color = colors.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (message != null) Text(message.orEmpty(),
            color = if (savedSuccessfully) colors.primary else colors.error,
            style = MaterialTheme.typography.bodySmall)
        if (state.elapsedMs == 0L) {
            Text("Kaydedilen süre bugünkü çalışma günlüğüne eklenir.",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
    }

    if (showFullExamResultDialog) {
        val scope = examStore.wrongOutcomeScope()
        val curriculum = if (examState.examType == "AYT") "AYT" else "TYT"
        val field = runCatching { AytField.valueOf(scope.substringAfter("|", "SAYISAL")) }.getOrDefault(AytField.SAYISAL)
        val type = if (curriculum == "AYT") ExamType.AYT else ExamType.TYT
        val baseConfigs = if (type == ExamType.TYT) SubjectConfigs.subjectsFor(ExamType.TYT) else SubjectConfigs.subjectsFor(field)
        val subjectTimes = mutableMapOf<String, Long>()
        var activeSubject: String? = null
        var cursor = 0L
        examState.splits.sortedBy { it.elapsedMs }.forEach { split ->
            if (activeSubject != null && split.elapsedMs > cursor) {
                val key = activeSubject!!
                subjectTimes[key] = (subjectTimes[key] ?: 0L) + split.elapsedMs - cursor
            }
            activeSubject = split.label.substringBefore(" · ").takeIf { it != "Genel Çalışma" }
            cursor = split.elapsedMs
        }
        if (activeSubject != null && state.elapsedMs > cursor) {
            val key = activeSubject!!
            subjectTimes[key] = (subjectTimes[key] ?: 0L) + state.elapsedMs - cursor
        }
        val timedSubjects = examState.splits.map { it.label.substringBefore(" · ") }.toSet()
        val configs = baseConfigs.flatMap { parent ->
            val children = SubjectConfigs.childrenOf(parent.name, type, field)
            if (fullExpandedBreakdowns[parent.name] == true || children.any { it.name in timedSubjects }) {
                children.ifEmpty { listOf(parent) }
            } else listOf(parent)
        }
        val results = configs.map { config ->
            val correct = fullCorrect[config.name]?.toIntOrNull() ?: 0
            val wrong = fullWrong[config.name]?.toIntOrNull() ?: 0
            SubjectResult(
                subject = config.name, correct = correct, wrong = wrong,
                blank = config.questionCount - correct - wrong,
                timeMinutes = ((subjectTimes[config.name] ?: 0L) / 60_000L).toInt(),
                weakTopics = examStore.wrongOutcomeIds(scope + "|" + config.name).toList()
            )
        }
        val valid = configs.all { config ->
            val correct = fullCorrect[config.name]?.toIntOrNull() ?: 0
            val wrong = fullWrong[config.name]?.toIntOrNull() ?: 0
            correct >= 0 && wrong >= 0 && correct + wrong <= config.questionCount
        }
        AlertDialog(
            onDismissRequest = { },
            title = { Text("$curriculum denemesi · Sonuçlar") },
            text = {
                Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Her dersin doğru ve yanlışını gir. Boşlar otomatik hesaplanır; süreler kronometreden alınır.")
                    baseConfigs.filter { SubjectConfigs.childrenOf(it.name, type, field).isNotEmpty() }
                        .forEach { parent ->
                            val expanded = fullExpandedBreakdowns[parent.name] == true ||
                                SubjectConfigs.childrenOf(parent.name, type, field).any { child ->
                                    examState.splits.any { it.label.substringBefore(" · ") == child.name }
                                }
                            FilterChip(
                                selected = expanded,
                                onClick = { fullExpandedBreakdowns[parent.name] = !expanded },
                                label = { Text(if (expanded) "${parent.name}: alt dersler açık" else "${parent.name}: alt derslere ayır") }
                            )
                        }
                    configs.forEach { config ->
                        val correct = fullCorrect[config.name].orEmpty()
                        val wrong = fullWrong[config.name].orEmpty()
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("${config.name} · ${config.questionCount} soru", fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(correct, { fullCorrect[config.name] = it.filter(Char::isDigit).take(3); fullResultError = null },
                                    label = { Text("Doğru") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                                OutlinedTextField(wrong, { fullWrong[config.name] = it.filter(Char::isDigit).take(3); fullResultError = null },
                                    label = { Text("Yanlış") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                            }
                            val blank = (config.questionCount - (correct.toIntOrNull() ?: 0) - (wrong.toIntOrNull() ?: 0)).coerceAtLeast(0)
                            Text("Boş: $blank · Süre: ${((subjectTimes[config.name] ?: 0L) / 60_000L)} dk", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            if ((wrong.toIntOrNull() ?: 0) > 0) {
                                val outcomeKey = scope + "|" + config.name
                                WrongOutcomePicker(subject = config.name, examType = type.name, aytField = field, outcomes = learningOutcomes,
                                    selectedIds = examStore.wrongOutcomeIds(outcomeKey), selectedReasons = examStore.wrongOutcomeReasons(outcomeKey),
                                    onSelectionChanged = { examStore.setWrongOutcomeIds(outcomeKey, it) },
                                    onReasonChanged = { id, reason -> examStore.setWrongOutcomeReason(outcomeKey, id, reason) })
                            }
                        }
                    }
                    if (fullResultError != null) Text(fullResultError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    if (!valid) Text("Doğru + yanlış, ilgili dersin soru sayısını aşamaz.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = !fullResultSaving, onClick = {
                    if (fullResultSaving) return@TextButton
                    if (!valid) fullResultError = "Doğru ve yanlış sayılarını kontrol et."
                    else {
                        val exam = Exam(id = System.currentTimeMillis(), title = "$curriculum Denemesi", date = java.time.LocalDate.now().toString(),
                            type = type, aytField = if (type == ExamType.AYT) field else null, subjects = results, isBranchExam = false)
                        fullResultSaving = true
                        coroutineScope.launch {
                            val journalResult = examStore.saveExamAndJournal(exam)
                            val hasPending = examStore.hasPendingSave()
                            if (journalResult is FocusSessionRepository.SaveResult.JournalError && !hasPending) {
                                fullResultError = "Kayıt başlatılamadı. Sonuç bilgilerin korunuyor; tekrar deneyebilirsin."
                                fullResultSaving = false
                                return@launch
                            }
                            onSaved()
                            savedSuccessfully = journalResult is FocusSessionRepository.SaveResult.Saved
                            message = when (journalResult) {
                                is FocusSessionRepository.SaveResult.Saved ->
                                    "$curriculum sonucu kaydedildi · ${exam.totalNet} net · ${exam.totalQuestions} soru"
                                FocusSessionRepository.SaveResult.DailyLimit ->
                                    "$curriculum sonucu kaydedildi · soru sayısı bir kez günlüğe eklendi; süre günlük sınıra takıldı."
                                FocusSessionRepository.SaveResult.NoTime ->
                                    "$curriculum sonucu kaydedildi · soru sayısı korundu; süre kaydı bekliyor."
                                FocusSessionRepository.SaveResult.JournalError ->
                                    "$curriculum sınav kaydı beklemede. Aynı sınav kimliğiyle tekrar deneyebilirsin."
                            }
                            state = store.snapshot(); examState = examStore.snapshot(); showFullExamResultDialog = false
                            fullResultSaving = false
                        }
                    }
                }) { Text("Sonucu kaydet") }
            },
            dismissButton = { TextButton(onClick = { showFullExamResultDialog = false }) { Text("Daha sonra") } }
        )
    }
    if (showBranchResultDialog) {
        val scope = examStore.wrongOutcomeScope()
        val curriculum = scope.substringBefore("|")
        val subject = examState.splits.lastOrNull()?.label?.substringBefore(" · ")
            ?.takeIf { it.isNotBlank() && it != "Genel Çalışma" } ?: "Matematik"
        val type = if (curriculum == "AYT") ExamType.AYT else ExamType.TYT
        val field = runCatching { AytField.valueOf(scope.substringAfter("|", "SAYISAL")) }
            .getOrDefault(AytField.SAYISAL)
        val total = SubjectConfigs.branchSubjectsFor(type, field)
            .firstOrNull { it.name == subject }?.questionCount ?: 40
        val correct = branchCorrect.toIntOrNull()
        val wrong = branchWrong.toIntOrNull()
        AlertDialog(
            onDismissRequest = { },
            title = { Text("$subject · Branş sonucu") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Süre tamamlandı. Deneme istatistiklerini gir.")
                    Text("Toplam soru: $total · Boş sayısı otomatik hesaplanır")
                    if ((branchWrong.toIntOrNull() ?: 0) > 0) {
                        val outcomeKey = scope + "|" + subject
                        WrongOutcomePicker(
                            subject = subject, examType = type.name, aytField = field,
                            outcomes = learningOutcomes,
                            selectedIds = examStore.wrongOutcomeIds(outcomeKey),
                            selectedReasons = examStore.wrongOutcomeReasons(outcomeKey),
                            onSelectionChanged = { examStore.setWrongOutcomeIds(outcomeKey, it) },
                            onReasonChanged = { id, reason -> examStore.setWrongOutcomeReason(outcomeKey, id, reason) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = branchCorrect,
                            onValueChange = { branchCorrect = it.filter(Char::isDigit).take(3); branchResultError = null },
                            label = { Text("Doğru") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = branchWrong,
                            onValueChange = { branchWrong = it.filter(Char::isDigit).take(3); branchResultError = null },
                            label = { Text("Yanlış") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("Boş: ${if (correct != null && wrong != null) (total - correct - wrong).coerceAtLeast(0) else "—"}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (branchResultError != null) Text(branchResultError.orEmpty(), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = !branchResultSaving, onClick = {
                    if (branchResultSaving) return@TextButton
                    if (correct == null || wrong == null ||
                        correct < 0 || wrong < 0 || correct + wrong > total) {
                        branchResultError = "Soru sayısını ve doğru/yanlış sayılarını kontrol et."
                    } else {
                        var branchElapsedMs = 0L
                        var activeBranch: String? = null
                        var branchCursor = 0L
                        examState.splits.sortedBy { it.elapsedMs }.forEach { split ->
                            if (activeBranch == subject && split.elapsedMs > branchCursor) {
                                branchElapsedMs += split.elapsedMs - branchCursor
                            }
                            activeBranch = split.label.substringBefore(" · ")
                            branchCursor = split.elapsedMs
                        }
                        if (activeBranch == subject && state.elapsedMs > branchCursor) {
                            branchElapsedMs += state.elapsedMs - branchCursor
                        }
                        val minutesSpent = (branchElapsedMs / 60_000L).toInt().coerceIn(0, if (type == ExamType.TYT) 165 else 180)
                        val exam = Exam(
                            id = System.currentTimeMillis(),
                            title = "$subject Branş Denemesi",
                            date = java.time.LocalDate.now().toString(),
                            type = type,
                            aytField = if (type == ExamType.AYT) field else null,
                            subjects = listOf(SubjectResult(
                                subject = subject,
                                correct = correct,
                                wrong = wrong,
                                blank = total - correct - wrong,
                                timeMinutes = minutesSpent,
                                weakTopics = if (wrong > 0) examStore.wrongOutcomeIds(scope + "|" + subject).toList() else emptyList()
                            )),
                            isBranchExam = true
                        )
                        branchResultSaving = true
                        coroutineScope.launch {
                            val journalResult = examStore.saveExamAndJournal(exam)
                            val hasPending = examStore.hasPendingSave()
                            if (journalResult is FocusSessionRepository.SaveResult.JournalError && !hasPending) {
                                branchResultError = "Kayıt başlatılamadı. Sonuç bilgilerin korunuyor; tekrar deneyebilirsin."
                                branchResultSaving = false
                                return@launch
                            }
                            onSaved()
                            savedSuccessfully = journalResult is FocusSessionRepository.SaveResult.Saved
                            message = when (journalResult) {
                                is FocusSessionRepository.SaveResult.Saved ->
                                    "Branş sonucu kaydedildi · ${exam.totalNet} net"
                                FocusSessionRepository.SaveResult.DailyLimit ->
                                    "Branş sonucu kaydedildi · soru sayısı bir kez günlüğe eklendi; süre günlük sınıra takıldı."
                                FocusSessionRepository.SaveResult.NoTime ->
                                    "Branş sonucu kaydedildi · soru sayısı korundu; süre kaydı bekliyor."
                                FocusSessionRepository.SaveResult.JournalError ->
                                    "Branş sınav kaydı beklemede. Aynı sınav kimliğiyle tekrar deneyebilirsin."
                            }
                            state = store.snapshot()
                            examState = examStore.snapshot()
                            showBranchResultDialog = false
                            branchResultSaving = false
                        }
                    }
                }) { Text("Sonucu kaydet") }
            },
            dismissButton = {
                TextButton(onClick = {
                    // Keep the completed timer intact; the result can be entered later.
                    showBranchResultDialog = false
                    branchResultHandled = false
                }) { Text("Daha sonra") }
            }
        )
    }

    if (customDurationDialog) {
        var hours by remember { mutableStateOf("2") }
        var minutes by remember { mutableStateOf("0") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { customDurationDialog = false },
            title = { Text("Özel geri sayım") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1 dakika – 24 saat arası süre belirle.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(hours, { hours = it; error = null },
                            label = { Text("Saat") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f))
                        OutlinedTextField(minutes, { minutes = it; error = null },
                            label = { Text("Dakika") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f))
                    }
                    if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val h = hours.toIntOrNull()
                    val m = minutes.toIntOrNull()
                    if (h == null || m == null || h !in 0..24 || m !in 0..59 ||
                        h * 60 + m !in 1..FocusSessionRepository.MAX_MINUTES) {
                        error = "Geçerli bir saat ve dakika gir (en fazla 24 saat)."
                    } else {
                        state = store.chooseDuration(h * 60 + m)
                        message = null
                        customDurationDialog = false
                    }
                }) { Text("Süreyi seç") }
            },
            dismissButton = {
                TextButton(onClick = { customDurationDialog = false }) { Text("Vazgeç") }
            }
        )
    }

    if (manualTimeDialog) {
        var hours by remember { mutableStateOf("0") }
        var minutes by remember { mutableStateOf("0") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { manualTimeDialog = false },
            title = { Text("Bugüne süre ekle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Girdiğin süre bugünkü çalışma toplamına EKLENİR. " +
                        "Aktif sayaç ayrıca kaydedilirse aynı süreyi iki kez saymamaya dikkat et.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(hours, { hours = it; error = null },
                            label = { Text("Saat") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f))
                        OutlinedTextField(minutes, { minutes = it; error = null },
                            label = { Text("Dakika") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f))
                    }
                    if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val h = hours.toIntOrNull()
                    val m = minutes.toIntOrNull()
                    if (h == null || m == null || h !in 0..24 || m !in 0..59 ||
                        h * 60 + m !in 1..FocusSessionRepository.MAX_MINUTES) {
                        error = "Geçerli bir süre gir (1 dakika – 24 saat)."
                    } else {
                        when (store.addManualMinutes(h * 60 + m)) {
                            is FocusSessionRepository.SaveResult.Saved -> {
                                onSaved()
                                savedSuccessfully = true
                                message = "${h * 60 + m} dk bugünkü çalışma toplamına eklendi."
                                manualTimeDialog = false
                            }
                            FocusSessionRepository.SaveResult.DailyLimit ->
                                error = "Bugünün toplam çalışma süresi 24 saati aşamaz."
                            FocusSessionRepository.SaveResult.NoTime ->
                                error = "Süre sıfırdan büyük olmalı."
                            FocusSessionRepository.SaveResult.JournalError ->
                                error = "Günlük çalışma geçmişi okunamadı veya kaydedilemedi."
                        }
                    }
                }) { Text("Bugüne ekle") }
            },
            dismissButton = {
                TextButton(onClick = { manualTimeDialog = false }) { Text("Vazgeç") }
            }
        )
    }
}
