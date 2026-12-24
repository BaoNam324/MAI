package com.mai.agent.ai

import com.mai.agent.ai.schema.ActionEnvelope
import com.mai.agent.ai.schema.ScreenSnapshot
import kotlinx.coroutines.flow.Flow

enum class ProviderMode {
    OFFICIAL_API,
    WEB_SESSION_BRIDGE,
}

data class ProviderCapabilities(
    val supportsNativeToolCalling: Boolean,
    val supportsStreaming: Boolean,
    val supportsVision: Boolean,
    val requiresManualWebLogin: Boolean = false,
)

data class ProviderConfig(
    val id: String,
    val displayName: String,
    val mode: ProviderMode,
    val modelId: String,
    val baseUrl: String? = null,
    val apiKey: String? = null,
    val enabled: Boolean = true,
)

data class AiRequest(
    val userGoal: String,
    val snapshot: ScreenSnapshot,
    val historySummary: List<String> = emptyList(),
    /**
     * Ảnh chụp màn hình (JPEG, nén 80%, cạnh dài <= 1080px) cho Vision Fallback
     * khi cây UI rỗng (Canvas/Game) hoặc AI trả `need_vision`.
     */
    val screenshotJpegBytes: ByteArray? = null,
)

sealed interface AiStreamEvent {
    data class TextDelta(val delta: String) : AiStreamEvent
    data class EnvelopeReady(val envelope: ActionEnvelope, val earlyAborted: Boolean) : AiStreamEvent
    data class Failure(val message: String, val recoverable: Boolean = true) : AiStreamEvent
}

interface AiProvider {
    val id: String
    val displayName: String
    val mode: ProviderMode
    val capabilities: ProviderCapabilities

    suspend fun isReady(): Boolean
    fun streamActions(request: AiRequest): Flow<AiStreamEvent>
}
