package com.mai.agent.ai.api

import android.util.Base64
import com.mai.agent.ai.AiProvider
import com.mai.agent.ai.AiRequest
import com.mai.agent.ai.AiStreamEvent
import com.mai.agent.ai.ProviderCapabilities
import com.mai.agent.ai.ProviderMode
import com.mai.agent.ai.schema.MaiJson
import com.mai.agent.ai.schema.StreamJsonParser
import com.mai.agent.ai.schema.SystemPrompts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Universal OpenAI-compatible SSE streaming provider covering OpenAI, DeepSeek,
 * Groq, OpenRouter, xAI Grok, and Custom Local/Self-hosted endpoints.
 */
class OpenAiCompatibleProvider(
    private val settingsProvider: () -> SavedProviderSettings,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build(),
) : AiProvider {

    override val id: String = "openai_compatible"
    override val displayName: String = "OpenAI-Compatible (OpenAI / DeepSeek / Groq / Local)"
    override val mode: ProviderMode = ProviderMode.OFFICIAL_API
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        supportsNativeToolCalling = true,
        supportsStreaming = true,
        supportsVision = true,
    )

    override suspend fun isReady(): Boolean {
        val s = settingsProvider()
        return s.openAiBaseUrl.isNotBlank() && (s.openAiApiKey.isNotBlank() || s.openAiBaseUrl.contains("localhost") || s.openAiBaseUrl.contains("127.0.0.1"))
    }

    override fun streamActions(request: AiRequest): Flow<AiStreamEvent> = flow {
        val settings = settingsProvider()
        val baseUrl = settings.openAiBaseUrl.trimEnd('/')
        if (baseUrl.isBlank()) {
            emit(AiStreamEvent.Failure("Chưa cấu hình Base URL cho OpenAI-Compatible API."))
            return@flow
        }

        val userPrompt = buildString {
            append("Mục tiêu người dùng: ").append(request.userGoal).append("\n\n")
            if (request.historySummary.isNotEmpty()) {
                append("Các bước đã làm:\n")
                request.historySummary.takeLast(5).forEach { append("- ").append(it).append('\n') }
                append('\n')
            }
            if (request.screenshotJpegBytes != null) {
                append("(Đã đính kèm ảnh chụp màn hình hiện tại — hãy nhìn ảnh khi cây UI rỗng.)\n\n")
            }
            append("Màn hình hiện tại:\n")
            append(request.snapshot.toCompactPrompt())
        }

        // Chuẩn OpenAI vision: content multipart với image_url dạng data URI.
        // Model không hỗ trợ ảnh có thể trả lỗi — người dùng tự chọn model vision.
        val userContent = if (request.screenshotJpegBytes != null) {
            val dataUri = "data:image/jpeg;base64," +
                Base64.encodeToString(request.screenshotJpegBytes, Base64.NO_WRAP)
            buildJsonArray {
                addJsonObject {
                    put("type", "image_url")
                    put("image_url", buildJsonObject { put("url", dataUri) })
                }
                addJsonObject {
                    put("type", "text")
                    put("text", userPrompt)
                }
            }
        } else {
            JsonPrimitive(userPrompt)
        }

        val payload = buildJsonObject {
            put("model", ModelDefaults.openAi(settings.openAiModel, baseUrl))
            put("stream", true)
            // Model suy luận của OpenAI từ chối temperature khác mặc định.
            if (!ModelDefaults.isOpenAiHost(baseUrl)) put("temperature", 0.1)
            put("messages", buildJsonArray {
                addJsonObject {
                    put("role", "system")
                    put("content", SystemPrompts.CORE_SCHEMA_PROMPT)
                }
                addJsonObject {
                    put("role", "user")
                    put("content", userContent)
                }
            })
        }.toString()

        val reqBuilder = Request.Builder()
            .url("$baseUrl/chat/completions")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        if (settings.openAiApiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${settings.openAiApiKey}")
        }

        val call = httpClient.newCall(reqBuilder.build())
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string()?.take(240).orEmpty()
                    emit(AiStreamEvent.Failure("API lỗi ${response.code}: $err"))
                    return@flow
                }
                val reader = response.body?.charStream()?.buffered() ?: run {
                    emit(AiStreamEvent.Failure("Phản hồi rỗng từ API."))
                    return@flow
                }

                val parser = StreamJsonParser()
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val current = line ?: continue
                    if (!current.startsWith("data:")) continue
                    val data = current.removePrefix("data:").trim()
                    if (data.isBlank() || data == "[DONE]") continue

                    val delta = extractDelta(data) ?: continue
                    emit(AiStreamEvent.TextDelta(delta))

                    val envelope = runCatching { parser.feedAndDecode(delta) }.getOrNull()
                    if (envelope != null) {
                        call.cancel()
                        emit(AiStreamEvent.EnvelopeReady(envelope, earlyAborted = true))
                        return@flow
                    }
                }
                emit(AiStreamEvent.Failure("Không đọc được ActionEnvelope hợp lệ từ API."))
            }
        } catch (t: Throwable) {
            if (!call.isCanceled()) {
                emit(AiStreamEvent.Failure("Lỗi kết nối API: ${t.message}"))
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun extractDelta(rawSseJson: String): String? = runCatching {
        val root = MaiJson.parseToJsonElement(rawSseJson).jsonObject
        val choices = root["choices"]?.jsonArray ?: return null
        val delta = choices.firstOrNull()?.jsonObject?.get("delta")?.jsonObject ?: return null
        delta["content"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()
}
