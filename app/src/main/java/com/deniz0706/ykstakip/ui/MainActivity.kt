package com.deniz0706.ykstakip.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deniz0706.ykstakip.LegacyMigrationState
import com.deniz0706.ykstakip.YksApp
import com.deniz0706.ykstakip.ui.navigation.YksShell
import com.deniz0706.ykstakip.ui.theme.YksTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as YksApp
        setContent {
            val migrationState by app.legacyMigrationState.collectAsState()
            when (val state = migrationState) {
                LegacyMigrationState.Ready -> YksShell(context = this@MainActivity)
                LegacyMigrationState.Running -> YksTheme {
                    StartupMigrationScreen(
                        title = "Veriler hazırlanıyor",
                        detail = "Eski kayıtların güvenli aktarımı tamamlanınca uygulama açılacak."
                    )
                }
                is LegacyMigrationState.Failed -> YksTheme {
                    StartupMigrationScreen(
                        title = "Eski veriler aktarılamadı",
                        detail = state.message,
                        onRetry = app::retryLegacyDataMigration
                    )
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun StartupMigrationScreen(
    title: String,
    detail: String,
    onRetry: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (onRetry == null) {
                CircularProgressIndicator()
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (onRetry != null) {
                Spacer(modifier = Modifier.height(20.dp))
                Button(onClick = onRetry) {
                    Text("Yeniden dene")
                }
            }
        }
    }
}
