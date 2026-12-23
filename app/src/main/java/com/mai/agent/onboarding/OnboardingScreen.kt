package com.mai.agent.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mai.agent.engine.accessibility.AgentAccessibilityService

@Composable
fun OnboardingScreen(
    oemProfile: OemProfile,
    onContinueToDashboard: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val accessibilityEnabled by AgentAccessibilityService.isConnected.collectAsState()
    var overlayGranted by remember { mutableStateOf(OemPermissionNavigator.isOverlayGranted(context)) }
    var batteryIgnored by remember {
        mutableStateOf(OemPermissionNavigator.isBatteryOptimizationIgnored(context))
    }
    var microphoneGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        microphoneGranted = grants[Manifest.permission.RECORD_AUDIO] == true
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = OemPermissionNavigator.isOverlayGranted(context)
                batteryIgnored = OemPermissionNavigator.isBatteryOptimizationIgnored(context)
                microphoneGranted =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Thiết lập MAI",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Zero-Dependency: Không Root, không Shizuku, không ADB.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                AssistChip(
                    onClick = {},
                    label = {
                        Text("${oemProfile.manufacturerLabel} • ${oemProfile.romName}")
                    },
                )
                Spacer(Modifier.height(4.dp))
            }

            items(oemProfile.steps, key = { it.id }) { step ->
                val isDone = when (step.actionType) {
                    PermissionActionType.ACCESSIBILITY -> accessibilityEnabled
                    PermissionActionType.OVERLAY -> overlayGranted
                    PermissionActionType.MICROPHONE -> microphoneGranted
                    PermissionActionType.AUTOSTART_BATTERY -> batteryIgnored
                    else -> false
                }

                PermissionStepCard(
                    step = step,
                    isDone = isDone,
                    onAction = {
                        when (step.actionType) {
                            PermissionActionType.ACCESSIBILITY ->
                                OemPermissionNavigator.openAccessibilitySettings(context)
                            PermissionActionType.OVERLAY ->
                                OemPermissionNavigator.openOverlaySettings(context)
                            PermissionActionType.MICROPHONE -> {
                                val permissions: Array<String> =
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        arrayOf(
                                            Manifest.permission.RECORD_AUDIO,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        )
                                    } else {
                                        arrayOf(Manifest.permission.RECORD_AUDIO)
                                    }
                                permissionLauncher.launch(permissions)
                            }
                            PermissionActionType.AUTOSTART_BATTERY ->
                                OemPermissionNavigator.openOemAutostartOrBattery(context, oemProfile.type)
                            PermissionActionType.NOTIFICATION_LISTENER ->
                                OemPermissionNavigator.openNotificationListenerSettings(context)
                            PermissionActionType.LOCK_RECENTS_GUIDE ->
                                OemPermissionNavigator.openAppDetails(context)
                        }
                    },
                )
            }

            item {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onContinueToDashboard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = if (accessibilityEnabled && overlayGranted) {
                            "Bắt đầu dùng MAI"
                        } else {
                            "Vào bảng điều khiển (cấu hình sau)"
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun PermissionStepCard(
    step: OemGuidanceStep,
    isDone: Boolean,
    onAction: () -> Unit,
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = step.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (step.actionType != PermissionActionType.LOCK_RECENTS_GUIDE) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (isDone) "Đã cấp quyền" else "Mở cài đặt")
                }
            }
        }
    }
}
