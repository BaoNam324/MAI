package com.mai.agent

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.mai.agent.engine.accessibility.AgentAccessibilityService
import com.mai.agent.onboarding.OemProfileDetector
import com.mai.agent.onboarding.OnboardingScreen
import com.mai.agent.ui.DashboardScreen
import com.mai.agent.ui.theme.MaiTheme

class MainActivity : ComponentActivity() {

    private var pendingStartVoice = false

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.RECORD_AUDIO] == true
        if (granted && pendingStartVoice) {
            pendingStartVoice = false
            (application as? MaiApp)?.voice?.startListening()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as MaiApp
        val oemProfile = OemProfileDetector.detect(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            display = Build.DISPLAY.orEmpty(),
        )

        setContent {
            MaiTheme {
                var showOnboarding by remember {
                    mutableStateOf(!AgentAccessibilityService.isConnected.value)
                }
                var settings by remember { mutableStateOf(app.currentSettings) }
                var voiceSettings by remember { mutableStateOf(app.voicePreferences.get()) }

                if (showOnboarding) {
                    OnboardingScreen(
                        oemProfile = oemProfile,
                        onContinueToDashboard = { showOnboarding = false },
                    )
                } else {
                    DashboardScreen(
                        oemProfile = oemProfile,
                        coordinator = app.coordinator,
                        providerSettings = settings,
                        onSaveSettings = { updated ->
                            settings = updated
                            app.updateProviderSettings(updated)
                        },
                        onOpenOnboarding = { showOnboarding = true },
                        voiceSettings = voiceSettings,
                        onSaveVoiceSettings = { updated ->
                            voiceSettings = updated
                            app.updateVoiceSettings(updated)
                        },
                        onTestVoice = { app.voice.speakTest() },
                        onClearLocalCache = { onDone -> app.localCacheControl.clearAll(onDone) },
                    )
                }
            }
        }

        handleVoiceIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleVoiceIntent(intent)
    }

    private fun handleVoiceIntent(intent: Intent?) {
        val wantsVoice = intent?.action == Intent.ACTION_ASSIST ||
            intent?.getBooleanExtra(EXTRA_REQUEST_MIC, false) == true
        if (!wantsVoice) return

        val app = application as? MaiApp ?: return
        if (hasMicrophone()) {
            app.voice.startListening()
        } else {
            pendingStartVoice = true
            micPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
        }
    }

    private fun hasMicrophone(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        const val EXTRA_REQUEST_MIC = "extra_request_mic"
    }
}
