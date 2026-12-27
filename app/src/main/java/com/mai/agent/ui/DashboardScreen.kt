package com.mai.agent.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mai.agent.ai.api.SavedProviderSettings
import com.mai.agent.engine.AgentLoopCoordinator
import com.mai.agent.engine.AgentRunUiState
import com.mai.agent.engine.accessibility.AgentAccessibilityService
import com.mai.agent.onboarding.OemProfile
import com.mai.agent.voice.SavedVoiceSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    oemProfile: OemProfile,
    coordinator: AgentLoopCoordinator,
    providerSettings: SavedProviderSettings,
    onSaveSettings: (SavedProviderSettings) -> Unit,
    onOpenOnboarding: () -> Unit,
    voiceSettings: SavedVoiceSettings,
    onSaveVoiceSettings: (SavedVoiceSettings) -> Unit,
    onTestVoice: () -> Unit,
    onClearLocalCache: ((Boolean) -> Unit) -> Unit = { it(true) },
) {
    val engineConnected by AgentAccessibilityService.isConnected.collectAsStateWithLifecycle()
    val runState by coordinator.uiState.collectAsStateWithLifecycle()

    val activeService = AgentAccessibilityService.current()
    val pendingConfirm by (activeService?.safetyGuardrail?.pendingConfirmation
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsStateWithLifecycle()

    var commandText by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }

    pendingConfirm?.let { confirm ->
        AlertDialog(
            onDismissRequest = { activeService?.safetyGuardrail?.resolveConfirmation(false) },
            title = { Text(confirm.title) },
            text = {
                Text("${confirm.reason}\n\nThao tác: ${confirm.actionSummary}")
            },
            confirmButton = {
                Button(onClick = { activeService?.safetyGuardrail?.resolveConfirmation(true) }) {
                    Text("Cho phép chạy")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeService?.safetyGuardrail?.resolveConfirmation(false) }) {
                    Text("Hủy ngay")
                }
            },
        )
    }

    if (showSettings) {
        SettingsSheet(
            initialSettings = providerSettings,
            initialVoiceSettings = voiceSettings,
            onDismiss = { showSettings = false },
            onSave = onSaveSettings,
            onSaveVoice = onSaveVoiceSettings,
            onOpenOnboarding = onOpenOnboarding,
            onTestVoice = onTestVoice,
            onClearLocalCache = onClearLocalCache,
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "MAI",
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Cài đặt MAI",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusPillCard(
                title = "Zero-ADB Engine",
                status = if (engineConnected) "Sẵn sàng" else "Chưa bật",
                detail = "${oemProfile.manufacturerLabel} • ${oemProfile.romName}",
                highlight = engineConnected,
            )

            StatusPillCard(
                title = "AI Provider",
                status = providerSettings.activeProviderId,
                detail = "Bấm biểu tượng Cài đặt góc phải để đổi API Key, Model hoặc đăng nhập Web Bridge.",
                highlight = true,
            )

            when (val st = runState) {
                is AgentRunUiState.Working -> {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Vòng ${st.stepCount}: ${st.statusText}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { coordinator.emergencyStop() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null)
                                Text("  Dừng khẩn cấp (Emergency Stop)")
                            }
                        }
                    }
                }
                is AgentRunUiState.Completed -> {
                    StatusPillCard("Kết quả gần nhất", "Hoàn tất", st.reply, highlight = true)
                }
                is AgentRunUiState.NeedsUser -> {
                    StatusPillCard("MAI cần bạn hỗ trợ", "Tạm dừng", st.question, highlight = false)
                }
                is AgentRunUiState.Failed -> {
                    StatusPillCard("Trạng thái", "Cần kiểm tra", st.error, highlight = false)
                }
                AgentRunUiState.Idle -> Unit
            }

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    placeholder = { Text("Yêu cầu MAI làm gì trên máy...") },
                    shape = RoundedCornerShape(24.dp),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                FilledIconButton(
                    onClick = {
                        if (commandText.isNotBlank()) {
                            coordinator.runGoal(commandText)
                            commandText = ""
                        }
                    },
                ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Gửi lệnh cho MAI")
                }
            }
        }
    }
}

@Composable
private fun StatusPillCard(
    title: String,
    status: String,
    detail: String,
    highlight: Boolean,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (highlight) MaterialTheme.colorScheme.primary else Color(0xFFF59E0B),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
