package com.sierracode.norte

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.sierracode.norte.data.settings.AppThemeConfig
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.ui.NorteNavHost
import com.sierracode.norte.ui.theme.NorteTheme
import com.sierracode.norte.workers.ReminderSupport
import com.sierracode.norte.feature.onboarding.OnboardingScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsStore: SettingsStore

    private var pendingDocumentIds by mutableStateOf<List<String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pendingDocumentIds = readDocumentIds(intent)
        setContent {
            val settings by settingsStore.settings.collectAsState(initial = null)
            val isDark = when (settings?.themeConfig) {
                AppThemeConfig.LIGHT -> false
                AppThemeConfig.DARK -> true
                AppThemeConfig.SYSTEM, null -> isSystemInDarkTheme()
            }

            NorteTheme(darkTheme = isDark) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when (settings?.onboardingCompleted) {
                        null -> Unit                       // cargando DataStore: pantalla en blanco un instante
                        false -> OnboardingScreen()
                        true -> NorteNavHost(
                            pendingDocumentIds = pendingDocumentIds,
                            onDeepLinkHandled = { pendingDocumentIds = null }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDocumentIds = readDocumentIds(intent)
    }

    private fun readDocumentIds(intent: Intent?): List<String>? {
        val ids = intent?.getStringArrayListExtra(ReminderSupport.EXTRA_DOCUMENT_IDS)
        intent?.removeExtra(ReminderSupport.EXTRA_DOCUMENT_IDS)
        return ids?.takeIf { it.isNotEmpty() }
    }
}