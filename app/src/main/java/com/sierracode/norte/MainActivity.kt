package com.sierracode.norte

import android.view.WindowManager

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sierracode.norte.data.settings.AppThemeConfig
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.ui.NorteNavHost
import com.sierracode.norte.ui.theme.NorteTheme
import com.sierracode.norte.workers.ReminderSupport
import com.sierracode.norte.workers.SalaryReminderWorker
import com.sierracode.norte.util.APP_LOCK_AUTHENTICATORS
import com.sierracode.norte.util.canUseAppLock
import com.sierracode.norte.feature.onboarding.OnboardingScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var settingsStore: SettingsStore

    private var keepSplash = true
    private var locked by mutableStateOf(true)
    private var lastBackgroundAt = 0L
    private var authenticating = false
    private var pendingDocumentIds by mutableStateOf<List<String>?>(null)
    private var pendingSalaryId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        splash.setKeepOnScreenCondition { keepSplash }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        locked = savedInstanceState?.getBoolean(KEY_LOCKED, true) ?: true
        pendingDocumentIds = readDocumentIds(intent)
        pendingSalaryId = readSalaryId(intent)
        setContent {
            val settings by settingsStore.settings.collectAsState(initial = null)
            LaunchedEffect(settings) { if (settings != null) keepSplash = false }
            LaunchedEffect(settings?.appLockEnabled, locked) {
                if (settings?.appLockEnabled == true && locked) showUnlockPrompt()
            }
            LaunchedEffect(settings?.appLockEnabled) {
                if (settings?.appLockEnabled == true) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            val isDark = when (settings?.themeConfig) {
                AppThemeConfig.LIGHT -> false
                AppThemeConfig.DARK -> true
                AppThemeConfig.SYSTEM, null -> isSystemInDarkTheme()
            }

            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark }
                )
                onDispose { }
            }

            NorteTheme(darkTheme = isDark) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        when (settings?.onboardingCompleted) {
                            null -> Unit                       // cargando DataStore: pantalla en blanco un instante
                            false -> OnboardingScreen()
                            true -> NorteNavHost(
                                pendingDocumentIds = pendingDocumentIds,
                                onDeepLinkHandled = { pendingDocumentIds = null },
                                pendingSalaryId = pendingSalaryId,
                                onSalaryDeepLinkHandled = { pendingSalaryId = null }
                            )
                        }
                    }
                    if (settings?.appLockEnabled == true && locked) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .background(colorResource(R.color.ic_launcher_background)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(R.mipmap.ic_launcher_foreground),
                                            contentDescription = stringResource(R.string.app_name),
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(24.dp))
                                    Button(onClick = ::showUnlockPrompt) {
                                        Text(stringResource(R.string.app_lock_button))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Solo se conserva "desbloqueado" al rotar; en cualquier otro caso (p. ej. proceso eliminado) queda bloqueado.
        outState.putBoolean(KEY_LOCKED, if (isChangingConfigurations) locked else true)
    }

    override fun onStop() {
        super.onStop()
        lastBackgroundAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        if (lastBackgroundAt != 0L && SystemClock.elapsedRealtime() - lastBackgroundAt > 30_000L) {
            locked = true
        }
    }

    private fun showUnlockPrompt() {
        if (authenticating) return
        if (!canUseAppLock(this)) {
            locked = false
            return
        }
        authenticating = true

        val biometricPrompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    locked = false
                    authenticating = false
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    authenticating = false
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.app_lock_prompt_title))
            .setAllowedAuthenticators(APP_LOCK_AUTHENTICATORS)
            .build()
        biometricPrompt.authenticate(promptInfo)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDocumentIds = readDocumentIds(intent)
        pendingSalaryId = readSalaryId(intent)
    }

    private fun readDocumentIds(intent: Intent?): List<String>? {
        val ids = intent?.getStringArrayListExtra(ReminderSupport.EXTRA_DOCUMENT_IDS)
        intent?.removeExtra(ReminderSupport.EXTRA_DOCUMENT_IDS)
        return ids?.takeIf { it.isNotEmpty() }
    }

    private fun readSalaryId(intent: Intent?): String? {
        val id = intent?.getStringExtra(SalaryReminderWorker.EXTRA_SALARY_ID)
        intent?.removeExtra(SalaryReminderWorker.EXTRA_SALARY_ID)
        return id?.takeIf { it.isNotBlank() }
    }

    private companion object {
        const val KEY_LOCKED = "locked"
    }
}