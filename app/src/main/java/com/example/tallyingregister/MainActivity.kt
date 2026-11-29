package com.example.tallyingregister

import android.app.ActivityManager
import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.fragment.app.FragmentActivity
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.example.tallyingregister.data.preferences.ThemePreference
import com.example.tallyingregister.presentation.RegisterApp
import com.example.tallyingregister.presentation.RegisterViewModel
import com.example.tallyingregister.ui.theme.TallyingRegisterTheme

class MainActivity : FragmentActivity() {
    private val viewModel: RegisterViewModel by viewModels {
        val app = application as TallyApplication
        RegisterViewModel.Factory(
            app.repository,
            app.preferencesRepository,
            app.backupService,
            app.securityRepository,
            app.applicationContext
        )
    }

    private var isRegisterUnlocked by androidx.compose.runtime.mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val preferences by viewModel.preferences.collectAsState()
            val darkTheme = when (preferences.theme) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }
            TallyingRegisterTheme(darkTheme = darkTheme) {
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        density = density.density,
                        fontScale = density.fontScale * preferences.fontScale
                    )
                ) {
                    RegisterApp(
                        viewModel = viewModel,
                        onUnlocked = { isRegisterUnlocked = true },
                        isUnlocked = isRegisterUnlocked,
                        onRequestBiometric = ::requestBiometricUnlock,
                        onEraseLocalData = ::eraseAllLocalData
                    )
                }
            }
        }
    }

    override fun onStop() {
        isRegisterUnlocked = false
        super.onStop()
    }

    private fun requestBiometricUnlock() {
        val prompt = androidx.biometric.BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: androidx.biometric.BiometricPrompt.AuthenticationResult
                ) {
                    isRegisterUnlocked = true
                }
            }
        )
        val promptInfo = androidx.biometric.BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Tally Register")
            .setSubtitle("Authenticate to access reports on this device")
            .setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("Use PIN")
            .build()
        prompt.authenticate(promptInfo)
    }

    private fun eraseAllLocalData() {
        val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        if (!activityManager.clearApplicationUserData()) {
            viewModel.reportMessage("Android could not erase this app's local data. You can uninstall the app to remove it.")
        }
    }
}
