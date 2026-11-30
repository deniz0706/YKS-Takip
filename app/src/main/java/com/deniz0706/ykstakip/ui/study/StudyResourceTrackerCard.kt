package com.deniz0706.ykstakip.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.data.StudyResource
import com.deniz0706.ykstakip.data.StudyResourceRepository

@Composable
fun StudyResourceTrackerCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember(context) { StudyResourceRepository(context) }
    var resources by remember(repository) { mutableStateOf(repository.getAll()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, repository) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resources = repository.getAll()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var editing by remember { mutableStateOf<StudyResource?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Kaynak / kitap takibi", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = {
                    editing = null
                    showEditor = true
                }) { Text("Kaynak ekle") }
            }
            if (resources.isEmpty()) {
                Text(
                    "Kitaplarını ekle; sayfa ve test ilerlemeni burada takip et.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            resources.forEach { resource ->
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(resource.title, style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f))
                        Text("${(resource.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                    }
                    LinearProgressIndicator(
                        progress = resource.progress,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Sayfa %${(resource.pageProgress * 100).toInt()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Test %${(resource.testProgress * 100).toInt()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LinearProgressIndicator(
                        progress = resource.pageProgress,
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                    LinearProgressIndicator(
                        progress = resource.testProgress,
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        "Sayfa: ${resource.completedPages}/${resource.totalPages} · Test: ${resource.completedTests}/${resource.totalTests}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {
                            editing = resource
                            showEditor = true
                        }) { Text("Düzenle") }
                        TextButton(onClick = {
                            repository.delete(resource.id)
                            resources = repository.getAll()
                        }) { Text("Sil") }
                    }
                }
            }
        }
    }

    if (showEditor) {
        val initial = editing
        var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
        var totalPages by remember(initial) { mutableStateOf(initial?.totalPages?.toString() ?: "0") }
        var completedPages by remember(initial) { mutableStateOf(initial?.completedPages?.toString() ?: "0") }
        var totalTests by remember(initial) { mutableStateOf(initial?.totalTests?.toString() ?: "0") }
        var completedTests by remember(initial) { mutableStateOf(initial?.completedTests?.toString() ?: "0") }
        val valid = title.isNotBlank() &&
            (totalPages.toIntOrNull() ?: -1) >= 0 &&
            (completedPages.toIntOrNull() ?: -1) >= 0 &&
            (totalTests.toIntOrNull() ?: -1) >= 0 &&
            (completedTests.toIntOrNull() ?: -1) >= 0 &&
            (completedPages.toIntOrNull() ?: Int.MAX_VALUE) <= (totalPages.toIntOrNull() ?: -1) &&
            (completedTests.toIntOrNull() ?: Int.MAX_VALUE) <= (totalTests.toIntOrNull() ?: -1)
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (initial == null) "Kaynak ekle" else "Kaynağı düzenle") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(title, { title = it }, label = { Text("Kitap / kaynak adı") },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(totalPages, { totalPages = it.filter(Char::isDigit) },
                        label = { Text("Toplam sayfa") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(completedPages, { completedPages = it.filter(Char::isDigit) },
                        label = { Text("Tamamlanan sayfa") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(totalTests, { totalTests = it.filter(Char::isDigit) },
                        label = { Text("Toplam test") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(completedTests, { completedTests = it.filter(Char::isDigit) },
                        label = { Text("Tamamlanan test") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    repository.save(
                        StudyResource(
                            id = initial?.id ?: System.currentTimeMillis(),
                            title = title.trim(),
                            totalPages = totalPages.toInt(),
                            completedPages = completedPages.toInt(),
                            totalTests = totalTests.toInt(),
                            completedTests = completedTests.toInt()
                        )
                    )
                    resources = repository.getAll()
                    showEditor = false
                }) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("Vazgeç") }
            }
        )
    }
}
