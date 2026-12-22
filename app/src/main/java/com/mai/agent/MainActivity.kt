package com.mai.agent

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.mai.agent.engine.accessibility.AgentAccessibilityService
import com.mai.agent.onboarding.OemProfileDetector
import com.mai.agent.onboarding.OnboardingScreen
import com.mai.agent.ui.DashboardScreen
import com.mai.agent.ui.theme.MaiTheme

class MainActivity : ComponentActivity() {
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
                    )
                }
            }
        }
    }
}
