package com.deniz0706.ykstakip.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import com.deniz0706.ykstakip.ui.components.YksOutlineButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.LearningOutcome
import com.deniz0706.ykstakip.util.LearningFields

@Composable
internal fun WrongOutcomePicker(
    subject: String,
    examType: String,
    aytField: AytField,
    outcomes: List<LearningOutcome>,
    selectedIds: Set<String>,
    selectedReasons: Map<String, String>,
    onSelectionChanged: (Set<String>) -> Unit,
    onReasonChanged: (String, String) -> Unit,
    selectionTitle: String = "Yanlış kazanımları seç",
    dialogTitle: String = "$subject · Yanlış kazanımlar",
    showReasons: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember(subject) { mutableStateOf(false) }
    var search by remember(subject) { mutableStateOf("") }
    val available = remember(outcomes, subject, examType, aytField) {
        outcomes.filter { outcome ->
            val matchesSubject = when (subject) {
                "Fen Bilimleri" -> outcome.subject in setOf("Fizik", "Kimya", "Biyoloji")
                "Sosyal Bilimler" -> outcome.subject in setOf("Tarih", "Coğrafya", "Felsefe", "Din Kültürü ve Ahlak Bilgisi")
                "Matematik" -> outcome.subject in setOf("Matematik", "Geometri")
                else -> outcome.subject == subject
            }
            outcome.examType == examType && matchesSubject &&
                LearningFields.includes(examType, outcome.subject, aytField)
        }.sortedWith(compareBy<LearningOutcome> { it.subject }.thenBy { it.topic }.thenBy { it.title })
    }
    YksOutlineButton(
        text = if (selectedIds.isEmpty()) selectionTitle
            else "${selectedIds.size} kazanım seçildi · Düzenle",
        onClick = { expanded = true },
        modifier = Modifier.fillMaxWidth()
    )
    if (!expanded) return
    val filtered = available.filter {
        search.isBlank() || it.topic.contains(search, true) || it.title.contains(search, true)
    }
    AlertDialog(
        onDismissRequest = { expanded = false },
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search, onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Konu veya kazanım ara") }
                )
                Text("${selectedIds.size} seçili · Yalnızca bu derse ait kazanımlar",
                    style = MaterialTheme.typography.labelSmall, color = colors.primary)
                Column(
                    Modifier.fillMaxWidth().height(360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    filtered.groupBy { it.subject to it.topic }.forEach { (group, rows) ->
                        val heading = if (subject == "Fen Bilimleri" || subject == "Sosyal Bilimler" || (subject == "Matematik" && group.first == "Geometri"))
                            "${group.first} · ${group.second}" else group.second
                        Text(heading, style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        rows.forEach { outcome ->
                            val selected = outcome.id in selectedIds
                            Surface(
                                onClick = {
                                    onSelectionChanged(if (selected) selectedIds - outcome.id else selectedIds + outcome.id)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                                border = BorderStroke(1.dp,
                                    if (selected) colors.primary else colors.outlineVariant)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = selected,
                                        onCheckedChange = {
                                            onSelectionChanged(if (it) selectedIds + outcome.id else selectedIds - outcome.id)
                                        }
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(outcome.title, style = MaterialTheme.typography.bodySmall,
                                            color = if (selected) colors.onPrimaryContainer else colors.onSurface)
                                        if (selected && showReasons) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                FilterChip(
                                                    selected = selectedReasons[outcome.id] != "DIKKAT",
                                                    onClick = { onReasonChanged(outcome.id, "BILGI") },
                                                    label = { Text("Bilgi eksikliği") }
                                                )
                                                FilterChip(
                                                    selected = selectedReasons[outcome.id] == "DIKKAT",
                                                    onClick = { onReasonChanged(outcome.id, "DIKKAT") },
                                                    label = { Text("Dikkat hatası") }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (filtered.isEmpty()) Text("Bu aramayla eşleşen kazanım bulunamadı.")
                }
            }
        },
        confirmButton = { TextButton(onClick = { expanded = false }) { Text("Tamam") } },
        dismissButton = {
            TextButton(onClick = { onSelectionChanged(emptySet()); expanded = false }) { Text("Seçimi temizle") }
        }
    )
}
