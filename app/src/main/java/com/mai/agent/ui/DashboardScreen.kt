package com.mai.agent.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mai.agent.engine.accessibility.AgentAccessibilityService
import com.mai.agent.onboarding.OemProfile

@Composable
fun DashboardScreen(
    oemProfile: OemProfile,
    onOpenOnboarding: () -> Unit,
) {
    val engineConnected by AgentAccessibilityService.isConnected.collectAsState()

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "MAI",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "Mobile AI Automation • Giai đoạn 1 (v0.1 Foundation)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            StatusCard(
                title = "Lõi Zero-ADB (Accessibility)",
                status = if (engineConnected) "Đã kết nối" else "Chưa bật",
                detail = "Nén cây UI [1..N], thực thi trực tiếp & Event-Driven Wait sẽ kích hoạt ở Giai đoạn 2.",
            )

            StatusCard(
                title = "Hồ sơ thiết bị (OEM)",
                status = oemProfile.romName,
                detail = "Hãng máy: ${oemProfile.manufacturerLabel} • ${if (oemProfile.isChineseRom) "ROM nội địa / tối ưu pin chặt" else "ROM chuẩn"}",
            )

            StatusCard(
                title = "Hệ thống đa AI (API + Web Bridge)",
                status = "Schema v1 sẵn sàng",
                detail = "Hỗ trợ 10 loại hành động, Early Stream Abort và Safety Guardrails. Các adapter kết nối ở Giai đoạn 2.",
            )

            Spacer(Modifier.weight(1f))

            OutlinedButton(
                onClick = onOpenOnboarding,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Mở lại hướng dẫn cấp quyền theo hãng máy")
            }
        }
    }
}

@Composable
private fun StatusCard(
    title: String,
    status: String,
    detail: String,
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
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
