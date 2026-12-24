package com.mai.agent.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mai.agent.ai.api.SavedProviderSettings
import com.mai.agent.ai.web.WebLoginActivity
import com.mai.agent.ai.web.WebProviderTarget
import com.mai.agent.voice.SavedVoiceSettings
import kotlinx.coroutines.delay

/**
 * Flat, single-surface Settings Hub (<= 2 levels, zero nested menu trees)
 * for AI providers, API keys, Web Session Bridge logins, voice/TTS and triggers.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    initialSettings: SavedProviderSettings,
    initialVoiceSettings: SavedVoiceSettings,
    onDismiss: () -> Unit,
    onSave: (SavedProviderSettings) -> Unit,
    onSaveVoice: (SavedVoiceSettings) -> Unit,
    onOpenOnboarding: () -> Unit,
    onTestVoice: () -> Unit,
    onClearLocalCache: ((Boolean) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(initialSettings) { mutableStateOf(initialSettings) }
    var voiceDraft by remember(initialVoiceSettings) { mutableStateOf(initialVoiceSettings) }
    var cacheMessage by remember { mutableStateOf<String?>(null) }
    var clearingCache by remember { mutableStateOf(false) }

    // Dòng thông báo nhỏ tự tắt sau vài giây, không cần thêm hộp thoại.
    LaunchedEffect(cacheMessage) {
        if (cacheMessage != null) {
            delay(2_500L)
            cacheMessage = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Cài đặt MAI",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            Text(
                text = "Nhà cung cấp AI đang dùng",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val options = listOf(
                    "gemini_api" to "Gemini API",
                    "openai_compatible" to "OpenAI / DeepSeek / Groq",
                    "claude_api" to "Claude API",
                    WebProviderTarget.GEMINI_WEB.id to "Gemini Web",
                    WebProviderTarget.CHATGPT_WEB.id to "ChatGPT Web",
                )
                options.forEach { (id, label) ->
                    FilterChip(
                        selected = draft.activeProviderId == id,
                        onClick = { draft = draft.copy(activeProviderId = id) },
                        label = { Text(label) },
                    )
                }
            }

            when (draft.activeProviderId) {
                "gemini_api" -> {
                    OutlinedTextField(
                        value = draft.geminiApiKey,
                        onValueChange = { draft = draft.copy(geminiApiKey = it) },
                        label = { Text("Gemini API Key (Google AI Studio)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = draft.geminiModel,
                        onValueChange = { draft = draft.copy(geminiModel = it) },
                        label = { Text("Model (vd: gemini-2.5-flash)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                "openai_compatible" -> {
                    OutlinedTextField(
                        value = draft.openAiBaseUrl,
                        onValueChange = { draft = draft.copy(openAiBaseUrl = it) },
                        label = { Text("Base URL (OpenAI / DeepSeek / Groq / Local)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = draft.openAiApiKey,
                        onValueChange = { draft = draft.copy(openAiApiKey = it) },
                        label = { Text("API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = draft.openAiModel,
                        onValueChange = { draft = draft.copy(openAiModel = it) },
                        label = { Text("Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                "claude_api" -> {
                    OutlinedTextField(
                        value = draft.claudeApiKey,
                        onValueChange = { draft = draft.copy(claudeApiKey = it) },
                        label = { Text("Anthropic Claude API Key (sk-ant-...)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = draft.claudeModel,
                        onValueChange = { draft = draft.copy(claudeModel = it) },
                        label = { Text("Claude Model (vd: claude-sonnet-4-20250514)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                WebProviderTarget.GEMINI_WEB.id -> {
                    Text(
                        text = "Chế độ Web Session Bridge dùng phiên đăng nhập thật qua CookieManager + DOM Injection (miễn phí API).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { WebLoginActivity.launch(context, WebProviderTarget.GEMINI_WEB) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Đăng nhập tài khoản Gemini Web")
                    }
                }
                WebProviderTarget.CHATGPT_WEB.id -> {
                    Text(
                        text = "Chế độ Web Session Bridge dùng phiên đăng nhập thật qua CookieManager + DOM Injection (miễn phí API).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { WebLoginActivity.launch(context, WebProviderTarget.CHATGPT_WEB) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Đăng nhập tài khoản ChatGPT Web")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Giọng nói & cách gọi MAI",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            VoiceToggle(
                title = "Bật trợ lý giọng nói",
                subtitle = "Quả cầu nổi, nhận dạng tiếng Việt và đọc câu trả lời.",
                checked = voiceDraft.voiceEnabled,
                onChange = { voiceDraft = voiceDraft.copy(voiceEnabled = it) },
            )
            VoiceToggle(
                title = "Hội thoại liên tục",
                subtitle = "Tự mở mic lại sau khi MAI đọc xong câu trả lời.",
                checked = voiceDraft.continuousMode,
                onChange = { voiceDraft = voiceDraft.copy(continuousMode = it) },
            )
            VoiceToggle(
                title = "Đọc câu trả lời",
                subtitle = "Dùng giọng đọc tiếng Việt trên máy cho kết quả của MAI.",
                checked = voiceDraft.speakReplies,
                onChange = { voiceDraft = voiceDraft.copy(speakReplies = it) },
            )
            VoiceToggle(
                title = "Hiện quả cầu nổi",
                subtitle = "Quả cầu sóng âm trên mọi màn hình (kéo được).",
                checked = voiceDraft.showOrb,
                onChange = { voiceDraft = voiceDraft.copy(showOrb = it) },
            )
            VoiceToggle(
                title = "Nhấn giữ Giảm âm lượng",
                subtitle = "Giữ nút Giảm âm lượng ~0,65 giây để gọi MAI. Có thể hiện thanh âm lượng trên một số ROM.",
                checked = voiceDraft.volumeDownTrigger,
                onChange = { voiceDraft = voiceDraft.copy(volumeDownTrigger = it) },
            )
            VoiceToggle(
                title = "Rung nhẹ khi tương tác",
                subtitle = "Haptic tinh tế khi bắt đầu nghe, barge-in và dừng khẩn cấp.",
                checked = voiceDraft.hapticsEnabled,
                onChange = { voiceDraft = voiceDraft.copy(hapticsEnabled = it) },
            )

            Text(
                text = "Tốc độ đọc",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.8f to "Chậm", 1.0f to "Vừa", 1.25f to "Nhanh").forEach { (rate, label) ->
                    FilterChip(
                        selected = kotlin.math.abs(voiceDraft.speechRate - rate) < 0.05f,
                        onClick = { voiceDraft = voiceDraft.copy(speechRate = rate) },
                        label = { Text("$label (${rate}x)") },
                    )
                }
            }

            OutlinedButton(
                onClick = onTestVoice,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Nghe thử giọng nói")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Bộ nhớ cục bộ (chạy nhanh không cần AI)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            VoiceToggle(
                title = "Ghi nhớ lệnh hay dùng",
                subtitle = "Lặp lại lệnh quen thuộc ngay trên máy (kể cả khi mất mạng). Luôn bỏ qua thao tác nhạy cảm và tự quên khi màn hình đổi.",
                checked = draft.localCacheEnabled,
                onChange = { draft = draft.copy(localCacheEnabled = it) },
            )
            OutlinedButton(
                onClick = {
                    clearingCache = true
                    onClearLocalCache { ok ->
                        clearingCache = false
                        cacheMessage = if (ok) "Đã xóa bộ nhớ cục bộ." else "Không xóa được bộ nhớ cục bộ."
                    }
                },
                enabled = !clearingCache,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (clearingCache) "Đang xóa..." else "Xóa toàn bộ lệnh đã ghi nhớ")
            }
            cacheMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenOnboarding()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Kiểm tra lại quyền theo hãng máy (OEM)")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Đóng")
                }
                Button(
                    onClick = {
                        onSave(draft)
                        onSaveVoice(voiceDraft)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Lưu thay đổi")
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun VoiceToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
        )
    }
}
