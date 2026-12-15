package com.example.safecopy

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.safecopy.domain.auth.AutoLockController
import com.example.safecopy.domain.auth.SessionManager
import com.example.safecopy.domain.settings.SecuritySettings
import com.example.safecopy.domain.settings.SecuritySettingsRepository
import com.example.safecopy.ui.navigation.SafeCopyNavHost
import com.example.safecopy.ui.theme.SafecopyTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
// FragmentActivity, а не ComponentActivity: этого требует BiometricPrompt.
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var sessionManager: SessionManager

    @Inject
    lateinit var securitySettingsRepository: SecuritySettingsRepository

    private lateinit var autoLockController: AutoLockController

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        autoLockController = AutoLockController(sessionManager, securitySettingsRepository, lifecycleScope)
        applySecuritySettings(securitySettingsRepository.settings.value)
        enableEdgeToEdge()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                securitySettingsRepository.settings.collect(::applySecuritySettings)
            }
        }

        setContent {
            SafecopyTheme {
                val isUnlocked by sessionManager.isUnlocked.collectAsStateWithLifecycle()
                SafeCopyNavHost(isUnlocked = isUnlocked)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        autoLockController.onForeground()
    }

    override fun onStop() {
        autoLockController.onBackground()
        super.onStop()
    }

    private fun applySecuritySettings(settings: SecuritySettings) {
        // До Android 13 скрыть превью в Recents без FLAG_SECURE нельзя. На Android 13+ настройки независимы.
        val secure = settings.blockScreenshots ||
            (settings.hideInRecents && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
        if (secure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(!settings.hideInRecents)
        }
    }
}
