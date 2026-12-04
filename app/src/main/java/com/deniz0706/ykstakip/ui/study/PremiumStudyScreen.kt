package com.deniz0706.ykstakip.ui.study

import com.deniz0706.ykstakip.ui.theme.clayCanvas
import com.deniz0706.ykstakip.ui.theme.clayInset
import com.deniz0706.ykstakip.ui.theme.clayRaised
import com.deniz0706.ykstakip.ui.theme.clayEnter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ColorScheme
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
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.LearningOutcome
import com.deniz0706.ykstakip.domain.model.QuestionCard
import com.deniz0706.ykstakip.domain.model.QuestionStatus
import com.deniz0706.ykstakip.domain.model.StudyDay
import com.deniz0706.ykstakip.domain.model.StudyPlanItem
import com.deniz0706.ykstakip.ui.theme.YksTokens
import com.deniz0706.ykstakip.ui.theme.YksText
import com.deniz0706.ykstakip.util.Fmt
import com.deniz0706.ykstakip.util.ReviewAdvisor
import com.deniz0706.ykstakip.util.ExamErrorNotebook
import com.deniz0706.ykstakip.util.StudyPlanAnalytics
import com.deniz0706.ykstakip.util.ReviewSignal

/** Premium study planning and tracking screen for YKS Takip 4.0. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumStudyScreen(
    days: List<StudyDay>,
    plan: List<StudyPlanItem>,
    goal: Int?,
    exams: List<Exam>,
    learningOutcomes: List<LearningOutcome>,
    learningQuestions: List<QuestionCard>,
    learningField: AytField,
    onLearningFieldChange: (AytField) -> Unit,
    onLearningComplete: (String, Boolean) -> Unit,
    onLearningSubtopicComplete: (String, String, Boolean) -> Unit,
    onLearningWrong: (String) -> Unit,
    onLearningRequestReview: (String) -> Unit,
    onLearningReviewed: (String) -> Unit,
    onLearningPostpone: (String) -> Unit,
    onLearningCreate: (String, String, String, String) -> Unit,
    onLearningDelete: (String) -> Unit,
    onQuestionCreate: (String, String, String, QuestionStatus, String) -> String,
    onQuestionDelete: (String) -> Unit,
    onQuestionReview: (String, Boolean) -> Unit,
    onQuestionUnsolved: (String) -> Unit,
    onQuestionCapture: (String) -> Unit,
    onQuestionGallery: (String) -> Unit,
    onQuestionPhotoRemove: (String, String) -> Unit,
    onRequestReviewNotifications: () -> Unit,
    onSaveDay: (String, Int, Int) -> Unit,
    onAddPlan: (Int, String, String, String, String) -> Unit,
    onEditPlan: (StudyPlanItem) -> Unit,
    onTogglePlan: (Long) -> Unit,
    onOpenLearningFromPlan: (StudyPlanItem) -> Unit,
    onDeletePlan: (StudyPlanItem) -> Unit,
    initialSection: String = "today",
    onStudyRefresh: () -> Unit = {},
    onImportErrorSuggestion: (ExamErrorNotebook.Suggestion) -> Unit = {},
    onQuestionQuizReview: (String, Boolean, Int) -> Unit = { id, solved, _ ->
        onQuestionReview(id, solved)
    }
) {
    val c = MaterialTheme.colorScheme
    val prioritySignals = remember(learningOutcomes, learningQuestions, exams) {
        ReviewAdvisor.recommendations(outcomes = learningOutcomes, questions = learningQuestions, exams = exams)
    }
    var section by remember(initialSection) { mutableStateOf(initialSection) }
    var learningStartingPane by remember { mutableStateOf("outcomes") }
    var selectedDate by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDayEditor by remember { mutableStateOf(false) }
    val selectedDay = days.firstOrNull { it.date == selectedDate }

    if (section == "learning") {
        Column(modifier = Modifier.fillMaxSize().clayCanvas()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(
                    horizontal = YksTokens.Space.pageHorizontal,
                    vertical = YksTokens.Space.pageVertical
                ),
                verticalArrangement = Arrangement.spacedBy(YksTokens.Space.md)
            ) {
                PremiumSectionHeader(
                    title = "Çalışma Günlüğü",
                    subtitle = "Öğrenme merkezi · TYT ve AYT müfredatı",
                    colorScheme = c
                )
                PremiumStudyTabs(
                    sections = listOf(
                        "today" to "Bugün",
                        "plan" to "Haftalık Plan",
                        "learning" to "Öğrenme",
                        "analysis" to "Analiz"
                    ),
                    selected = section,
                    onSelect = { section = it }
                )
                TextButton(onClick = onRequestReviewNotifications) {
                    Text("Tekrar bildirimlerini yenile")
                }
            }
            LearningHubPanel(
                outcomes = learningOutcomes,
                questions = learningQuestions,
                signals = prioritySignals,
                errorSuggestions = ExamErrorNotebook.suggestions(
                    exams = exams,
                    outcomes = learningOutcomes,
                    questions = learningQuestions
                ),
                onImportErrorSuggestion = onImportErrorSuggestion,
                startingPane = learningStartingPane,
                startingExamType = "TYT",
                learningField = learningField,
                onLearningFieldChange = onLearningFieldChange,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onCompleted = onLearningComplete,
                onSubtopicCompleted = onLearningSubtopicComplete,
                onWrong = onLearningWrong,
                onRequestReview = onLearningRequestReview,
                onReviewed = onLearningReviewed,
                onPostponeReview = onLearningPostpone,
                onCreateOutcome = onLearningCreate,
                onDeleteOutcome = onLearningDelete,
                onCreateQuestion = onQuestionCreate,
                onDeleteQuestion = onQuestionDelete,
                onReviewQuestion = onQuestionReview,
                onMarkUnsolved = onQuestionUnsolved,
                onCapture = onQuestionCapture,
                onGallery = onQuestionGallery,
                onRemovePhoto = onQuestionPhotoRemove,
                onQuizReviewQuestion = onQuestionQuizReview
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.clayCanvas(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = YksTokens.Space.pageHorizontal,
                vertical = YksTokens.Space.pageVertical
            ),
            verticalArrangement = Arrangement.spacedBy(YksTokens.Space.section)
        ) {
            item {
                PremiumSectionHeader(
                    title = "Çalışma Günlüğü",
                    subtitle = "Günlük plan ve ilerleme",
                    colorScheme = c
                )
            }
            item {
                PremiumStudyTabs(
                    sections = listOf(
                        "today" to "Bugün",
                        "plan" to "Haftalık Plan",
                        "learning" to "Öğrenme",
                        "analysis" to "Analiz"
                    ),
                    selected = section,
                    onSelect = { section = it }
                )
            }
            item { Spacer(modifier = Modifier.height(YksTokens.Space.md)) }
            item {
                if (section == "today") {
                    Column(verticalArrangement = Arrangement.spacedBy(YksTokens.Space.md)) {
                        DailyQuestCard(
                            day = days.firstOrNull { it.date == java.time.LocalDate.now().toString() },
                            taggedErrorCount = learningQuestions.count {
                                !it.errorReason.isNullOrBlank() &&
                                    it.createdAt.take(10) == java.time.LocalDate.now().toString()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        PremiumTodaySection(
                        days = days,
                        goal = goal,
                        date = selectedDate,
                        onEditToday = { showDayEditor = true },
                        onPickDay = { showDatePicker = true },
                        plan = plan,
                        onTogglePlan = onTogglePlan,
                        onShowPlan = { section = "plan" },
                        onSaved = onStudyRefresh
                        )
                    }
                } else if (section == "plan") {
                    PremiumPlanSection(
                        plan = plan,
                        onAddPlan = onAddPlan,
                        onEditPlan = onEditPlan,
                        onTogglePlan = onTogglePlan,
                        onDeletePlan = onDeletePlan,
                        onOpenLearningFromPlan = onOpenLearningFromPlan,
                        prioritySignals = prioritySignals,
                        onOpenLearning = {
                            learningStartingPane = "review"
                            section = "learning"
                        }
                    )
                } else {
                    PremiumAnalysisSection(
                        days = days,
                        onEditDay = { date ->
                            selectedDate = date
                            showDayEditor = true
                        }
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(120.dp)) }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = runCatching {
                java.time.LocalDate.parse(selectedDate).atStartOfDay(java.time.ZoneOffset.UTC)
                    .toInstant().toEpochMilli()
            }.getOrNull()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        selectedDate = java.time.Instant.ofEpochMilli(millis)
                            .atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
                    }
                    showDatePicker = false
                }) { Text("Günü seç") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Vazgeç") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showDayEditor) {
        var questionDraft by remember(selectedDate, selectedDay) {
            mutableStateOf(selectedDay?.questionCount?.toString() ?: "0")
        }
        var minuteDraft by remember(selectedDate, selectedDay) {
            mutableStateOf(selectedDay?.studyMinutes?.toString() ?: "0")
        }
        val validDayValues = (questionDraft.toIntOrNull() ?: -1) >= 0 &&
            (minuteDraft.toIntOrNull() ?: -1) >= 0
        AlertDialog(
            onDismissRequest = { showDayEditor = false },
            title = { Text(selectedDate + " kaydını düzenle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = questionDraft,
                        onValueChange = { questionDraft = it.filter(Char::isDigit).take(5) },
                        label = { Text("Çözülen soru") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = minuteDraft,
                        onValueChange = { minuteDraft = it.filter(Char::isDigit).take(4) },
                        label = { Text("Çalışma süresi (dakika)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = validDayValues,
                    onClick = {
                        onSaveDay(selectedDate, questionDraft.toInt(), minuteDraft.toInt())
                        showDayEditor = false
                    }
                ) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { showDayEditor = false }) { Text("Vazgeç") }
            }
        )
    }
}

@Composable
private fun PremiumSectionHeader(
    title: String,
    subtitle: String,
    colorScheme: ColorScheme
) {
    val c = colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = YksText.pageTitle,
                color = c.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PremiumStudyTabs(
    sections: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        sections.forEachIndexed { index, (key, label) ->
            val isSelected = selected == key
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (isSelected) Modifier.clayEnter().clayRaised(
                            shape = RoundedCornerShape(YksTokens.Shape.input), depth = 7.dp,
                            tint = c.primaryContainer
                        ) else Modifier.clayEnter().clayInset(shape = RoundedCornerShape(YksTokens.Shape.input))
                    )
                    .clickable { onSelect(key) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = if (isSelected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    color = if (isSelected) c.onPrimaryContainer else c.onSurfaceVariant,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun PremiumTodaySection(
    days: List<StudyDay>,
    goal: Int?,
    date: String,
    onEditToday: () -> Unit,
    onPickDay: () -> Unit,
    plan: List<StudyPlanItem>,
    onTogglePlan: (Long) -> Unit,
    onShowPlan: () -> Unit,
    onSaved: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    val current = days.firstOrNull { it.date == date }
    val questions = current?.questionCount ?: 0
    val minutes = current?.studyMinutes ?: 0

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(YksTokens.Space.md)
    ) {
        Text(
            text = if (date == java.time.LocalDate.now().toString()) "Bugün" else date,
            style = MaterialTheme.typography.titleMedium,
            color = c.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(YksTokens.Space.md)
        ) {
            PremiumStatTile(
                label = "Çözülen Soru",
                value = questions.toString(),
                detail = "bugün",
                accent = c.primary,
                modifier = Modifier.weight(1f)
            )
            PremiumStatTile(
                label = "Çalışma Süresi",
                value = "$minutes dk",
                detail = "toplam",
                accent = c.secondary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(YksTokens.Space.sm)
        ) {
            PremiumActionTile(
                label = "Düzenle",
                icon = "",
                accent = c.primary,
                onClick = onEditToday,
                modifier = Modifier.weight(1f)
            )
            PremiumActionTile(
                label = "Gün Seç",
                icon = "▦",
                accent = c.secondary,
                onClick = onPickDay,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(YksTokens.Space.md))
        FocusSessionCard(
            onSaved = onSaved,
            modifier = Modifier.fillMaxWidth()
        )
        PomodoroBreakCard(
            date = java.time.LocalDate.now().toString(),
            modifier = Modifier.fillMaxWidth()
        )
        DailyCheckInCard(
            date = date,
            modifier = Modifier.fillMaxWidth()
        )
        StudyResourceTrackerCard(
            modifier = Modifier.fillMaxWidth()
        )
        val todayCalendarDay = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)
        TodayAgendaPanel(
            items = plan.filter { it.dayOfWeek == todayCalendarDay }.sortedBy { it.startTime },
            onToggle = onTogglePlan,
            onAdd = onShowPlan,
            onShowPlan = onShowPlan,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PremiumPlanSection(
    plan: List<StudyPlanItem>,
    onAddPlan: (Int, String, String, String, String) -> Unit,
    onEditPlan: (StudyPlanItem) -> Unit,
    onTogglePlan: (Long) -> Unit,
    onDeletePlan: (StudyPlanItem) -> Unit,
    onOpenLearningFromPlan: (StudyPlanItem) -> Unit,
    prioritySignals: List<ReviewSignal>,
    onOpenLearning: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    val planSummary = remember(plan) { StudyPlanAnalytics.summarize(plan) }
    val completionPercent = if (planSummary.plannedMinutes <= 0) 0
        else (planSummary.completedMinutes * 100 / planSummary.plannedMinutes).coerceIn(0, 100)
    val weekdays = listOf(
        2 to "Pazartesi", 3 to "Salı", 4 to "Çarşamba", 5 to "Perşembe",
        6 to "Cuma", 7 to "Cumartesi", 1 to "Pazar"
    )
    var addingDay by remember { mutableStateOf<Int?>(null) }
    var editingItem by remember { mutableStateOf<StudyPlanItem?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(YksTokens.Space.md)
    ) {
        Text("Haftalık Plan", style = MaterialTheme.typography.titleMedium, color = c.onSurfaceVariant)
        val calendarContext = androidx.compose.ui.platform.LocalContext.current
        TextButton(
            onClick = {
                runCatching { com.deniz0706.ykstakip.data.StudyPlanCalendarExport.share(calendarContext, plan) }
                    .onFailure {
                        android.widget.Toast.makeText(calendarContext, "Takvim dosyası oluşturulamadı.", android.widget.Toast.LENGTH_SHORT).show()
                    }
            },
            enabled = plan.isNotEmpty()
        ) { Text("Haftalık planı takvime aktar") }
        if (prioritySignals.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().clayEnter()
                    .clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 7.dp),
                shape = RoundedCornerShape(YksTokens.Shape.panel),
                elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 0.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Column(Modifier.padding(YksTokens.Space.cardContent), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SONUÇLARINA GÖRE ÖNCELİKLER", color = c.secondary,
                        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("Tekrar ve deneme kayıtlarından belirlenen konular",
                        color = c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    prioritySignals.take(3).forEach { signal ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${signal.outcome.subject} · ${signal.outcome.topic}",
                                color = c.onSurface, style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold)
                            Text(signal.explanation, color = c.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    TextButton(onClick = onOpenLearning, modifier = Modifier.align(Alignment.End)) {
                        Text("Tekrar merkezinde incele")
                    }
                }
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth().clayEnter()
                .clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 7.dp),
            shape = RoundedCornerShape(YksTokens.Shape.panel),
            elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 0.dp),
            colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Column(Modifier.padding(YksTokens.Space.cardContent),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PLAN ÖZETİ", color = c.secondary,
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Planlanan süre", color = c.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall)
                        Text("${planSummary.plannedMinutes / 60} sa ${planSummary.plannedMinutes % 60} dk",
                            color = c.onSurface, style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Tamamlanan süre", color = c.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall)
                        Text("${planSummary.completedMinutes / 60} sa ${planSummary.completedMinutes % 60} dk",
                            color = c.primary, style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold)
                    }
                }
                Text("$completionPercent% süre bazlı tamamlanma · ${planSummary.completedSessions}/${planSummary.totalSessions} oturum",
                    color = c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                planSummary.subjects.take(3).forEach { load ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(load.subject, color = c.onSurface,
                            style = MaterialTheme.typography.labelMedium)
                        Text("${load.completedMinutes}/${load.plannedMinutes} dk",
                            color = c.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Text(
            "Haftanın her günü için ders, konu ve saat ekleyin. Tamamlanan görevler haftalık olarak işaretlenir.",
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant
        )
        weekdays.forEach { (day, label) ->
            PremiumDayCard(
                label = label,
                items = plan.filter { it.dayOfWeek == day }.sortedBy { it.startTime },
                onAdd = { addingDay = day },
                onEdit = { editingItem = it },
                onToggle = onTogglePlan,
                onDelete = onDeletePlan,
                onOpenLearning = onOpenLearningFromPlan,
                colorScheme = c
            )
        }
    }

    if (addingDay != null || editingItem != null) {
        val targetDay = editingItem?.dayOfWeek ?: addingDay ?: 2
        var startTime by remember(editingItem, addingDay) {
            mutableStateOf(editingItem?.startTime ?: "09:00")
        }
        var endTime by remember(editingItem, addingDay) {
            mutableStateOf(editingItem?.endTime ?: "10:00")
        }
        var subject by remember(editingItem, addingDay) {
            mutableStateOf(editingItem?.subject.orEmpty())
        }
        var topic by remember(editingItem, addingDay) {
            mutableStateOf(editingItem?.topic.orEmpty())
        }
        val timePattern = Regex("(?:[01]\\d|2[0-3]):[0-5]\\d")
        val valid = timePattern.matches(startTime) && timePattern.matches(endTime) &&
            startTime < endTime && subject.isNotBlank()
        AlertDialog(
            onDismissRequest = { addingDay = null; editingItem = null },
            title = { Text(if (editingItem == null) "Programa ders ekle" else "Programı düzenle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Ders") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = topic,
                        onValueChange = { topic = it },
                        label = { Text("Konu (isteğe bağlı)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it.take(5) },
                        label = { Text("Başlangıç · SS:DD") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it.take(5) },
                        label = { Text("Bitiş · SS:DD") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Saat biçimi SS:DD olmalı. Bitiş saati başlangıçtan sonra olmalı.",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = valid,
                    onClick = {
                        val existing = editingItem
                        if (existing == null) {
                            onAddPlan(targetDay, startTime, endTime, subject.trim(), topic.trim())
                        } else {
                            onEditPlan(existing.copy(
                                startTime = startTime,
                                endTime = endTime,
                                subject = subject.trim(),
                                topic = topic.trim()
                            ))
                        }
                        addingDay = null
                        editingItem = null
                    }
                ) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { addingDay = null; editingItem = null }) { Text("Vazgeç") }
            }
        )
    }
}

@Composable
private fun PremiumDayCard(
    label: String,
    items: List<StudyPlanItem>,
    onAdd: () -> Unit,
    onEdit: (StudyPlanItem) -> Unit,
    onToggle: (Long) -> Unit,
    onDelete: (StudyPlanItem) -> Unit,
    onOpenLearning: (StudyPlanItem) -> Unit,
    colorScheme: ColorScheme
) {
    val c = colorScheme
    Card(
        modifier = Modifier.fillMaxWidth()
            .clayEnter().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 8.dp),
        shape = RoundedCornerShape(YksTokens.Shape.panel),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Column(modifier = Modifier.padding(YksTokens.Space.cardContent)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(label, style = MaterialTheme.typography.titleMedium,
                    color = c.onSurface, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onAdd) { Text("Ders ekle +") }
            }
            if (items.isEmpty()) {
                Text("Bu gün için plan yok.", style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant)
            } else {
                items.forEach { item ->
                    PremiumPlanItemRow(
                        item = item,
                        onToggle = { onToggle(item.id) },
                        onEdit = { onEdit(item) },
                        onDelete = { onDelete(item) },
                        onOpenLearning = { onOpenLearning(item) },
                        colorScheme = c
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun PremiumPlanItemRow(
    item: StudyPlanItem,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenLearning: () -> Unit,
    colorScheme: ColorScheme
) {
    val c = colorScheme
    Column(
        modifier = Modifier.fillMaxWidth()
            .clayEnter().clayInset(shape = RoundedCornerShape(YksTokens.Shape.control))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.subject,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    item.startTime + " – " + item.endTime +
                        if (item.topic.isNotBlank()) " · " + item.topic else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant
                )
            }
            Checkbox(checked = item.completed, onCheckedChange = { onToggle() })
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onOpenLearning) { Text("Konuya git") }
            TextButton(onClick = onEdit) { Text("Düzenle") }
            TextButton(onClick = onDelete) { Text("Sil") }
        }
    }
}

@Composable
private fun PremiumLearningSection(
    outcomes: List<LearningOutcome>,
    questions: List<QuestionCard>,
    field: AytField,
    onFieldChange: (AytField) -> Unit,
    onComplete: (String, Boolean) -> Unit,
    onSubtopicComplete: (String, String, Boolean) -> Unit,
    onWrong: (String) -> Unit,
    onRequestReview: (String) -> Unit,
    onReviewed: (String) -> Unit,
    onPostpone: (String) -> Unit,
    onCreate: (String, String, String, String) -> Unit,
    onDelete: (String) -> Unit,
    onQuestionCreate: (String, String, String, QuestionStatus, String) -> String,
    onQuestionDelete: (String) -> Unit,
    onQuestionReview: (String, Boolean) -> Unit,
    onQuestionUnsolved: (String) -> Unit,
    onQuestionCapture: (String) -> Unit,
    onQuestionGallery: (String) -> Unit,
    onQuestionPhotoRemove: (String, String) -> Unit,
    onRequestReviewNotifications: () -> Unit
) {
    val c = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(YksTokens.Space.md)
    ) {
        Text(
            text = "Öğrenme Kazanımları",
            style = MaterialTheme.typography.titleMedium,
            color = c.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Alan: ${field.label}",
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))

        outcomes.take(12).forEachIndexed { index, outcome ->
            PremiumLearningRow(
                outcome = outcome,
                colorScheme = c,
                onComplete = { onComplete(outcome.id, !outcome.completed) }
            )
            if (index < outcomes.take(12).lastIndex) {
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun PremiumLearningRow(
    outcome: LearningOutcome,
    colorScheme: ColorScheme,
    onComplete: () -> Unit
) {
    val c = colorScheme
    Row(
        modifier = Modifier.fillMaxWidth()
            .clayEnter().clayInset(shape = RoundedCornerShape(YksTokens.Shape.control))
            .clip(RoundedCornerShape(YksTokens.Shape.control))
            .padding(vertical = 8.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(YksTokens.Space.md)
    ) {
        Text(
            text = if (outcome.completed) "✓" else "○",
            color = if (outcome.completed) c.primary else c.onSurfaceVariant,
            style = MaterialTheme.typography.titleMedium
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${outcome.subject} · ${outcome.topic}",
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurface,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = outcome.title,
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant
            )
        }
        androidx.compose.material3.IconButton(
            onClick = onComplete,
        ) {
            Text(
                text = if (outcome.completed) "✓" else "□",
                color = if (outcome.completed) c.primary else c.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

@Composable
private fun PremiumAnalysisSection(
    days: List<StudyDay>,
    onEditDay: (String) -> Unit
) {
    val c = MaterialTheme.colorScheme
    val totalDays = days.size
    val totalMinutes = days.sumOf { it.studyMinutes }
    val totalQuestions = days.sumOf { it.questionCount }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(YksTokens.Space.md)
    ) {
        Text(
            text = "Analiz",
            style = MaterialTheme.typography.titleMedium,
            color = c.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Çalışma alışkanlıklarınızın gözden geçirilmesi",
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(YksTokens.Space.md)
        ) {
            PremiumStatTile(
                label = "Kayıtlı Gün",
                value = totalDays.toString(),
                accent = c.primary,
                modifier = Modifier.weight(1f)
            )
            PremiumStatTile(
                label = "Toplam Süre",
                value = "$totalMinutes dk",
                accent = c.secondary,
                modifier = Modifier.weight(1f)
            )
            PremiumStatTile(
                label = "Toplam Soru",
                value = totalQuestions.toString(),
                accent = c.tertiary,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(YksTokens.Space.md))
        StudyActivityHeatmap(
            days = days,
            onEditDay = onEditDay,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PremiumStatTile(
    label: String,
    value: String,
    detail: String = "",
    accent: Color,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier = modifier
             .clayEnter().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 8.dp)
            .clip(RoundedCornerShape(YksTokens.Shape.panel))
            .padding(YksTokens.Space.cardContent)
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = accent,
            fontWeight = FontWeight.Bold
        )
        if (detail.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = detail, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun PremiumActionTile(
    label: String,
    icon: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .height(76.dp)
            .clayEnter().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 8.dp)
            .clip(RoundedCornerShape(YksTokens.Shape.panel))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (icon.isNotBlank()) {
                Text(text = icon, style = MaterialTheme.typography.titleLarge, color = accent)
                Spacer(modifier = Modifier.height(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurface,
                fontWeight = FontWeight.Medium
            )
        }
    }
}