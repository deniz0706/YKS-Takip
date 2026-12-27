package com.deniz0706.ykstakip.ui.settings

import com.deniz0706.ykstakip.ui.theme.clayCanvas
import com.deniz0706.ykstakip.ui.theme.clayRaised
import com.deniz0706.ykstakip.ui.theme.clayEnter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.ui.theme.YksTokens
import com.deniz0706.ykstakip.ui.theme.YksText

/** Premium settings screen for YKS Takip 4.0. */
@Composable
fun PremiumSettingsScreen(
    selectedTheme: String,
    themeXp: Int = 0,
    onThemeChange: (String) -> Unit,
    tyt: String,
    ayt: String,
    obp: String,
    daily: String,
    studyHours: String,
    onSave: (String, String, String, String, String) -> String?,
    aiBaseUrl: String,
    aiModel: String,
    hasAiKey: Boolean,
    onSaveAi: (String, String, String) -> String?,
    onRemoveKey: () -> Boolean,
    onTestAi: () -> Unit,
    onImportExamJson: () -> Unit,
    onExportExamJson: () -> Unit,
    onImportSettingsJson: () -> Unit,
    onExportSettingsJson: () -> Unit,
    onImportStudy: () -> Unit,
    onExportStudy: () -> Unit,
    onUndoStudyImport: () -> Unit,
    learningZipBusy: Boolean,
    onExportLearningZip: () -> Unit,
    onImportLearningZip: () -> Unit,
    fullBackupBusy: Boolean,
    onExportFullBackup: () -> Unit,
    onImportFullBackup: () -> Unit,
    colorScheme: ColorScheme
) {
    val c = colorScheme

    LazyColumn(
        modifier = Modifier.clayCanvas(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = YksTokens.Space.pageHorizontal,
            vertical = YksTokens.Space.pageVertical
        ),
        verticalArrangement = Arrangement.spacedBy(YksTokens.Space.section)
    ) {
        // Header
        item {
            PremiumSectionHeader(
                title = "Ayarlar",
                subtitle = "Kişiselleştirme ve veri",
                colorScheme = c
            )
        }

        // Appearance section
        item {
            PremiumSettingsCard(
                title = "Görünüm",
                subtitle = "Çalışma XP’si biriktirerek yeni renk temaları aç.",
                colorScheme = c
            ) {
                Text(
                    text = "Tema galerisi",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                ThemePreviewSelector(
                    selected = selectedTheme,
                    totalXp = themeXp,
                    onSelect = onThemeChange,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item { Spacer(modifier = Modifier.height(YksTokens.Space.sm)) }

        // Goals section
        item {
            PremiumSettingsCard(
                title = "Hedefler",
                subtitle = "Sınav ve günlük çalışma hedeflerinizi ayarlayın.",
                colorScheme = c
            ) {
                PremiumGoalRow(
                    tyt = tyt,
                    ayt = ayt,
                    obp = obp,
                    daily = daily,
                    studyHours = studyHours,
                    onSave = onSave,
                    colorScheme = c
                )
            }
        }

        item { Spacer(modifier = Modifier.height(YksTokens.Space.sm)) }

        // AI section
        item {
            PremiumSettingsCard(
                title = "AI Koç Ayarları",
                subtitle = "NVIDIA AI bağlantınızı yapılandırın.",
                colorScheme = c
            ) {
                PremiumAiRow(
                    aiBaseUrl = aiBaseUrl,
                    aiModel = aiModel,
                    hasAiKey = hasAiKey,
                    onSaveAi = onSaveAi,
                    onRemoveKey = onRemoveKey,
                    onTestAi = onTestAi,
                    colorScheme = c
                )
            }
        }

        item { Spacer(modifier = Modifier.height(YksTokens.Space.sm)) }

        // Data management section
        item {
            PremiumSettingsCard(
                title = "Veri Yönetimi",
                subtitle = "Yedekleme ve geri yükleme araçları.",
                colorScheme = c
            ) {
                PremiumDataRow(
                    onImportExamJson = onImportExamJson,
                    onExportExamJson = onExportExamJson,
                    onImportSettingsJson = onImportSettingsJson,
                    onExportSettingsJson = onExportSettingsJson,
                    onImportStudy = onImportStudy,
                    onExportStudy = onExportStudy,
                    onUndoStudyImport = onUndoStudyImport,
                    learningZipBusy = learningZipBusy,
                    onExportLearningZip = onExportLearningZip,
                    onImportLearningZip = onImportLearningZip,
                    fullBackupBusy = fullBackupBusy,
                    onExportFullBackup = onExportFullBackup,
                    onImportFullBackup = onImportFullBackup,
                    colorScheme = c
                )
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "developed by deniz",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "01110011 01100101 01101110 01101001 00100000 11000011 10100111 01101111 01101011 00100000 01110011 01100101 01110110 01101001 01111001 01101111 01110010 01110101 01101101 00100000 01100101 01101100 01101001 01100110",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.onSurfaceVariant
                )
                Text(
                    text = "<3",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        item { Spacer(modifier = Modifier.height(72.dp)) }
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
private fun PremiumSettingsCard(
    title: String,
    subtitle: String,
    colorScheme: ColorScheme,
    content: @Composable () -> Unit
) {
    val c = colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().clayEnter().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.panel), depth = 8.dp),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(YksTokens.Shape.panel),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 0.dp),

        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(YksTokens.Space.cardContent)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = c.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
private fun PremiumThemeRow(
    selected: String,
    onSelect: (String) -> Unit,
    colorScheme: ColorScheme
) {
    val c = colorScheme
    val options = listOf(
        "light" to "Açık",
        "dark" to "Koyu",
        "aurora" to "Aurora",
        "system" to "Sistem"
    )
    options.chunked(2).forEach { row ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            row.forEach { (id, label) ->
                val isSelected = selected == id
                PremiumThemeChip(
                    id = id,
                    label = label,
                    isSelected = isSelected,
                    onSelect = { onSelect(id) },
                    colorScheme = c,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PremiumThemeChip(
    id: String,
    label: String,
    isSelected: Boolean,
    onSelect: () -> Unit,
    colorScheme: ColorScheme,
    modifier: Modifier = Modifier
) {
    val c = colorScheme
    androidx.compose.foundation.layout.Column(
        modifier = modifier
            .clayEnter().clayRaised(shape = RoundedCornerShape(YksTokens.Shape.input), depth = 7.dp,
                tint = if (isSelected) c.primaryContainer else c.surfaceContainer)
            .clickable { onSelect() }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isSelected) "✓ $label" else label,
            style = MaterialTheme.typography.titleMedium,
            color = c.onSurface,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun PremiumGoalRow(
    tyt: String,
    ayt: String,
    obp: String,
    daily: String,
    studyHours: String,
    onSave: (String, String, String, String, String) -> String?,
    colorScheme: ColorScheme
) {
    val c = colorScheme
    var tytValue by remember { mutableStateOf(tyt) }
    var aytValue by remember { mutableStateOf(ayt) }
    var obpValue by remember { mutableStateOf(obp) }
    var dailyValue by remember { mutableStateOf(daily) }
    var studyHoursValue by remember { mutableStateOf(studyHours) }
    var saveMessage by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.padding(horizontal = 12.dp)) {
        PremiumInputField(
            label = "TYT net hedefi · 0–120",
            value = tytValue,
            onValueChange = { tytValue = it },
            placeholder = "TYT",
            colorScheme = c
        )
        Spacer(modifier = Modifier.height(12.dp))
        PremiumInputField(
            label = "AYT net hedefi · 0–80",
            value = aytValue,
            onValueChange = { aytValue = it },
            placeholder = "AYT",
            colorScheme = c
        )
        Spacer(modifier = Modifier.height(12.dp))
        PremiumInputField(
            label = "OBP · 0–100",
            value = obpValue,
            onValueChange = { obpValue = it },
            placeholder = "OBP",
            colorScheme = c
        )
        Spacer(modifier = Modifier.height(12.dp))
        PremiumInputField(
            label = "Günlük soru hedefi",
            value = dailyValue,
            onValueChange = { dailyValue = it },
            placeholder = "Günlük",
            colorScheme = c
        )
        Spacer(modifier = Modifier.height(12.dp))
        PremiumInputField(
            label = "Çalışma süresi halkası ölçeği · 1–16 saat",
            value = studyHoursValue,
            onValueChange = { studyHoursValue = it.filter(Char::isDigit).take(2) },
            placeholder = "Saat",
            colorScheme = c
        )
        Spacer(modifier = Modifier.height(16.dp))
        val tytValid = tytValue.isBlank() || (tytValue.toFloatOrNull()?.let { it in 0f..120f } == true)
        val aytValid = aytValue.isBlank() || (aytValue.toFloatOrNull()?.let { it in 0f..80f } == true)
        val obpValid = obpValue.isBlank() || (obpValue.toFloatOrNull()?.let { it in 0f..100f } == true)
        val dailyValid = dailyValue.isBlank() || (dailyValue.toIntOrNull()?.let { it in 0..5000 } == true)
        val studyHoursValid = studyHoursValue.toIntOrNull()?.let { it in 1..16 } == true
        val valuesValid = tytValid && aytValid && obpValid && dailyValid && studyHoursValid
        androidx.compose.material3.Button(
            onClick = {
                saveMessage = if (!valuesValid) {
                    "TYT 0–120, AYT 0–80, OBP 0–100, soru hedefi 0–5000 ve çalışma hedefi 1–16 saat olmalı."
                } else {
                    onSave(tytValue, aytValue, obpValue, dailyValue, studyHoursValue) ?: "Hedefler kaydedildi."
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Kaydet")
        }
        saveMessage?.let { message ->
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = if (valuesValid) c.primary else c.error
            )
        }
    }
}

@Composable
private fun PremiumInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    colorScheme: ColorScheme
) {
    val c = colorScheme
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = c.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(4.dp))
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(placeholder) },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PremiumAiRow(
    aiBaseUrl: String,
    aiModel: String,
    hasAiKey: Boolean,
    onSaveAi: (String, String, String) -> String?,
    onRemoveKey: () -> Boolean,
    onTestAi: () -> Unit,
    colorScheme: ColorScheme
) {
    val c = colorScheme
    var keyValue by remember { mutableStateOf("") }
    var confirmRemoval by remember { mutableStateOf(false) }
    var showApiKey by remember { mutableStateOf(false) }
    var showNvidiaGuide by remember { mutableStateOf(false) }
    var saveMessage by remember { mutableStateOf<String?>(null) }
    var saveSucceeded by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    Column(modifier = Modifier.padding(horizontal = 12.dp)) {
        Text(
            text = if (hasAiKey) "API anahtarı bu cihazda kayıtlı." else "AI Koç'u kullanmak için NVIDIA API anahtarını bir kez eklemen gerekiyor.",
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Bağlantı testi NVIDIA’ya sabit bir test mesajı gönderir. Sohbet sırasında mesaj ve seçtiğin ekler yurt dışında işlenebilir. Paylaşımı her gönderimde ayrı onaylarsın.",
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedTextField(
            value = keyValue,
            onValueChange = { keyValue = it; saveMessage = null; saveSucceeded = false },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("NVIDIA API anahtarı") },
            placeholder = { Text(if (hasAiKey) "Değiştirmek için yeni anahtarı yapıştır" else "NVIDIA'dan kopyaladığın anahtarı yapıştır") },
            singleLine = true,
            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                TextButton(onClick = { showApiKey = !showApiKey }) {
                    Text(if (showApiKey) "Gizle" else "Göster")
                }
            }
        )
        TextButton(
            onClick = { showNvidiaGuide = true },
            modifier = Modifier.align(Alignment.Start)
        ) {
            Text("İlk kez API anahtarı alıyorum · Adım adım anlat")
        }
        Spacer(modifier = Modifier.height(8.dp))
        androidx.compose.material3.Button(
            onClick = {
                val error = onSaveAi(
                    keyValue,
                    "https://integrate.api.nvidia.com/v1",
                    "mistralai/mistral-large-4-1t-a52b"
                )
                saveSucceeded = error == null
                saveMessage = error ?: if (keyValue.isBlank() && hasAiKey) {
                    "Mevcut anahtarın korunuyor. Yeni anahtar girmedin."
                } else {
                    "API anahtarı güvenli şekilde kaydedildi."
                }
                if (error == null) keyValue = ""
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (hasAiKey) "Anahtarı kaydet / güncelle" else "API anahtarını kaydet")
        }
        androidx.compose.material3.OutlinedButton(
            onClick = onTestAi,
            modifier = Modifier.fillMaxWidth(),
            enabled = hasAiKey
        ) {
            Text("Bağlantıyı test et")
        }
        if (hasAiKey) {
            TextButton(onClick = { confirmRemoval = true }) { Text("Anahtarı cihazdan kaldır") }
        }
        if (confirmRemoval) {
            AlertDialog(
                onDismissRequest = { confirmRemoval = false },
                title = { Text("API anahtarı kaldırılsın mı?") },
                text = { Text("Bu işlem yalnızca cihazdaki anahtarı kaldırır. Anahtarı iptal etmek için NVIDIA hesabını kullan.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmRemoval = false
                        saveSucceeded = onRemoveKey()
                        if (saveSucceeded) keyValue = ""
                        saveMessage = if (saveSucceeded) "Anahtar kaldırıldı." else "Anahtar kaldırılamadı."
                    }) { Text("Kaldır") }
                },
                dismissButton = { TextButton(onClick = { confirmRemoval = false }) { Text("Vazgeç") } }
            )
        }
        saveMessage?.let { message ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = if (saveSucceeded) c.primary else c.error
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Güvenlik: Anahtarını kimseyle paylaşma. Ekran görüntüsünde gösterme veya mesajla gönderme. Anahtarın bu cihazda Android'in güvenli anahtar deposu kullanılarak şifreli saklanır.",
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant
        )
    }

    if (showNvidiaGuide) {
        AlertDialog(
            onDismissRequest = { showNvidiaGuide = false },
            title = { Text("NVIDIA API anahtarı · İlk kurulum") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Bu işlemi yalnızca bir kez yapacaksın. NVIDIA hesabı açacak, e-posta adresini doğrulayacak ve YKS Takip için bir API anahtarı oluşturacaksın.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text("1. NVIDIA'nın API anahtarı sayfasını aç", fontWeight = FontWeight.Bold)
                    Text("Aşağıdaki bağlantıya dokun. NVIDIA Build sayfası açılacak. Giriş yapman istenirse e-posta adresini yazıp Next / Continue düğmesine bas.")
                    TextButton(
                        onClick = { uriHandler.openUri("https://build.nvidia.com/settings/keys") },
                        modifier = Modifier.align(Alignment.Start)
                    ) { Text("NVIDIA API Keys sayfasını aç ↗") }

                    Text("2. Hesabın yoksa yeni hesap oluştur", fontWeight = FontWeight.Bold)
                    Text("Giriş ekranında Sign up / Create account / Register gibi bir seçenek görürsen ona dokun. İstenen ad, soyad, e-posta ve parola bilgilerini doldur. Kullanım koşullarını okuyup gerekli onayları vererek kayıt işlemini tamamla. Google gibi bir hesapla devam etme seçeneği sunulursa onu da kullanabilirsin.")
                    Text("Zaten NVIDIA hesabın varsa yeni hesap açma; mevcut hesabınla giriş yap.")

                    Text("3. E-posta adresini doğrula", fontWeight = FontWeight.Bold)
                    Text("NVIDIA kayıt sırasında e-posta adresine doğrulama bağlantısı veya tek kullanımlık kod gönderebilir. E-posta uygulamanı aç, NVIDIA'dan gelen iletiyi bul ve Verify email / Confirm email bağlantısına dokun ya da gelen kodu NVIDIA sayfasına gir. E-posta görünmüyorsa Gereksiz / Spam klasörünü kontrol et. Doğrulama tamamlanınca tarayıcıya dön ve istenirse hesabına yeniden giriş yap.")

                    Text("4. Telefon numaranı SMS ile doğrula", fontWeight = FontWeight.Bold)
                    Text("API anahtarı oluşturma izni için NVIDIA ayrıca telefon doğrulaması isteyebilir. Ülke listesinden Türkiye (+90) görünüyorsa seç. Telefon numaranı ülke kodunu tekrar etmeden gir; örneğin +90 seçiliyken numaranın başına yeniden +90 yazma. SMS kodu gönder düğmesine bas, telefonuna gelen tek kullanımlık kodu ekrandaki alana yaz ve doğrula. Kod gelmezse numarayı ve ülke kodunu kontrol et, kısa süre bekleyip yeniden dene. Çok sayıda art arda deneme yapma; numara geçici olarak sınırlandırılabilir.")

                    Text("Türkiye (+90) listede yoksa", fontWeight = FontWeight.Bold)
                    Text("Bu durumda yanlış ülke seçerek veya başka birinin numarasını kullanarak doğrulamayı aşmaya çalışma. NVIDIA'nın telefon doğrulama ülke listesinde Türkiye görünmüyorsa bu hesapla SMS adımını tamamlayamayabilirsin. NVIDIA Build destek ekibine help@build.nvidia.com adresinden yaz. Kayıt e-posta adresini, denediğin telefon ülke kodunu/numaranı ve ekranda gördüğün hata mesajını ekle; hata ekranının görüntüsünü de ekleyebilirsin. Tam telefon numaranı herkese açık forum gönderisine yazma.")

                    Text("5. API Keys bölümüne geç", fontWeight = FontWeight.Bold)
                    Text("E-posta ve istenmişse telefon doğrulaması tamamlandıktan sonra API Keys / Personal API Keys sayfasına dön. Açılmadıysa yukarıdaki bağlantıya yeniden dokun. Generate API Key / Create API Key düğmesini bul. 'API Access Unavailable' veya 'Please contact support to verify your account' mesajı çıkarsa anahtar oluşturma izni henüz açılmamıştır; destek ekibine başvur.")

                    Text("6. Anahtara bir isim ver", fontWeight = FontWeight.Bold)
                    Text("İsim alanı gösterilirse anahtarın nerede kullanılacağını anlatan bir ad yaz: YKS-Takip-Android. Bu yalnızca NVIDIA panelinde anahtarı tanımanı sağlayan etikettir; API anahtarının kendisi değildir. İsim alanı yoksa bu adımı atla.")

                    Text("7. Anahtarı oluştur ve hemen kopyala", fontWeight = FontWeight.Bold)
                    Text("Generate / Create düğmesine bas. NVIDIA kullanım koşulu veya onay ekranı gösterirse okuyup devam et. Oluşan uzun gizli anahtarı yanındaki Copy / kopyala simgesine dokunarak panoya kopyala. Anahtarın tamamı ekranda görünüyorsa metni seçip Copy de kullanabilirsin. Sayfayı kapatmadan ve başka yere geçmeden önce kopyalandığından emin ol; güvenlik nedeniyle anahtarın tamamı daha sonra yeniden gösterilmeyebilir.")

                    Text("8. YKS Takip'e dön ve yapıştır", fontWeight = FontWeight.Bold)
                    Text("YKS Takip uygulamasına dön. Ayarlar → AI Koç Ayarları bölümündeki NVIDIA API anahtarı alanına dokunup Yapıştır seçeneğini kullan. Anahtarın başında veya sonunda fazladan boşluk olmadığını kontrol et. Ardından API anahtarını kaydet düğmesine bas.")

                    Text("9. Bağlantıyı kontrol et", fontWeight = FontWeight.Bold)
                    Text("Kaydetme tamamlandıktan sonra Bağlantıyı test et düğmesine bas. Başarılı mesajı görürsen kurulum tamamdır. Bundan sonra AI Koç'u kullanmak için tekrar anahtar oluşturman gerekmez.")

                    Text("Bir sorun çıkarsa", fontWeight = FontWeight.Bold)
                    Text("• Giriş yapamıyorsan doğrulama e-postasını tamamladığından ve doğru e-posta hesabını kullandığından emin ol.\n• Anahtar reddedilirse NVIDIA panelinden yeni bir anahtar oluşturup tamamını yeniden kopyala.\n• Anahtarın tamamını sonradan göremiyorsan bu normal olabilir; yeni anahtar oluşturup uygulamadakini yenisiyle değiştir.\n• Anahtarını yanlışlıkla paylaştıysan NVIDIA panelinden o anahtarı iptal et / revoke et ve yenisini oluştur.")

                    Text(
                        "Önemli: API anahtarı parolan gibidir. Bize, başka kişilere veya herkese açık alanlara gönderme. NVIDIA hesabındaki API kullanımı NVIDIA'nın güncel limitlerine ve koşullarına tabidir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.error
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showNvidiaGuide = false }) { Text("Anladım") }
            }
        )
    }
}

@Composable
private fun PremiumDataRow(
    onImportExamJson: () -> Unit,
    onExportExamJson: () -> Unit,
    onImportSettingsJson: () -> Unit,
    onExportSettingsJson: () -> Unit,
    onImportStudy: () -> Unit,
    onExportStudy: () -> Unit,
    onUndoStudyImport: () -> Unit,
    learningZipBusy: Boolean,
    onExportLearningZip: () -> Unit,
    onImportLearningZip: () -> Unit,
    fullBackupBusy: Boolean,
    onExportFullBackup: () -> Unit,
    onImportFullBackup: () -> Unit,
    colorScheme: ColorScheme
) {
    val c = colorScheme
    Column(modifier = Modifier.padding(horizontal = 12.dp)) {
        // Full-device backup belongs directly inside Data Management.
        Text(
            text = "Tam yedek · ZIP",
            style = MaterialTheme.typography.titleMedium,
            color = c.onSurface,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Denemeler, çalışma geçmişi, kazanımlar, soru fotoğrafları ve uygulama ayarları tek dosyada.",
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        PremiumActionButton(
            label = if (fullBackupBusy) "Yedek hazırlanıyor…" else "Yeni tam yedek oluştur · ZIP",
            onClick = onExportFullBackup,
            enabled = !fullBackupBusy,
            accent = c.primary,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        PremiumOutlinedActionButton(
            label = if (fullBackupBusy) "İşlem sürüyor…" else "Tam yedeği içe aktar",
            onClick = onImportFullBackup,
            enabled = !fullBackupBusy,
            accent = c.primary,
            modifier = Modifier.fillMaxWidth()
        )
        if (fullBackupBusy) {
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                "Tam yedek işleniyor…",
                style = MaterialTheme.typography.labelSmall,
                color = c.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        androidx.compose.material3.HorizontalDivider(color = c.outlineVariant)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Denemeler · JSON",
            style = MaterialTheme.typography.titleMedium,
            color = c.onSurface,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Eski deneme JSON yedeklerinle uyumlu.",
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        PremiumActionButton(
            label = "Denemeleri JSON olarak yedekle",
            onClick = onExportExamJson,
            accent = c.primary,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        PremiumOutlinedActionButton(
            label = "Deneme JSON yedeğini içe aktar",
            onClick = onImportExamJson,
            accent = c.primary,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(20.dp))
        androidx.compose.material3.HorizontalDivider(color = c.outlineVariant)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Ayarlar · JSON",
            style = MaterialTheme.typography.titleMedium,
            color = c.onSurface,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "OBP, net hedefleri ve çalışma hedefi gibi ayarları yedekler.",
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        PremiumActionButton(
            label = "Ayarları JSON olarak yedekle",
            onClick = onExportSettingsJson,
            accent = c.primary,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        PremiumOutlinedActionButton(
            label = "Ayarlar JSON yedeğini içe aktar",
            onClick = onImportSettingsJson,
            accent = c.primary,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(20.dp))
        androidx.compose.material3.HorizontalDivider(
            color = c.outlineVariant
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Study history section
        Text(
            text = "Çalışma Geçmişi · JSON",
            style = MaterialTheme.typography.titleMedium,
            color = c.onSurface,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(12.dp))
        PremiumActionButton(
            label = "Çalışma geçmişini yedekle",
            onClick = onExportStudy,
            accent = c.primary,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        PremiumOutlinedActionButton(
            label = "Çalışma geçmişini içe aktar",
            onClick = onImportStudy,
            accent = c.primary,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(20.dp))
        androidx.compose.material3.HorizontalDivider(color = c.outlineVariant)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Öğrenme Arşivi · ZIP",
            style = MaterialTheme.typography.titleMedium,
            color = c.onSurface,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Kazanımlar, soru kartları ve bağlı fotoğrafları dışa aktarın veya geri yükleyin.",
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        PremiumActionButton(
            label = if (learningZipBusy) "Arşiv hazırlanıyor…" else "Öğrenme arşivini dışa aktar",
            onClick = onExportLearningZip,
            enabled = !learningZipBusy,
            accent = c.primary,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        PremiumOutlinedActionButton(
            label = if (learningZipBusy) "İşlem sürüyor…" else "Öğrenme arşivini içe aktar",
            onClick = onImportLearningZip,
            enabled = !learningZipBusy,
            accent = c.primary,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
        PremiumOutlinedActionButton(
            label = "Son çalışma içe aktarımını geri al",
            onClick = onUndoStudyImport,
            accent = c.secondary,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PremiumActionButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    androidx.compose.material3.Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
    ) {
        Text(label)
    }
}

@Composable
private fun PremiumOutlinedActionButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
    ) {
        Text(label)
    }
}