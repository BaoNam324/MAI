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
import java.io.BufferedReader
import java.util.concurrent.TimeUnit

/**
 * Official Google AI Studio (Gemini) streaming SSE provider with multimodal Vision
 * support and Early Stream Abort via StreamJsonParser.
 */
class GeminiApiProvider(
    private val settingsProvider: () -> SavedProviderSettings,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build(),
) : AiProvider {

    override val id: String = "gemini_api"
    override val displayName: String = "Gemini API (Google AI Studio)"
    override val mode: ProviderMode = ProviderMode.OFFICIAL_API
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        supportsNativeToolCalling = true,
        supportsStreaming = true,
        supportsVision = true,
    )

    override suspend fun isReady(): Boolean = settingsProvider().geminiApiKey.isNotBlank()

    override fun streamActions(request: AiRequest): Flow<AiStreamEvent> = flow {
        val settings = settingsProvider()
        if (settings.geminiApiKey.isBlank()) {
            emit(AiStreamEvent.Failure("Chưa nhập Gemini API Key trong Cài đặt."))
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

        val partsArray = buildJsonArray {
            addJsonObject { put("text", userPrompt) }
            request.screenshotJpegBytes?.let { jpeg ->
                addJsonObject {
                    put("inlineData", buildJsonObject {
                        put("mimeType", "image/jpeg")
                        put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))
                    })
                }
            }
        }

        val payload = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    addJsonObject { put("text", SystemPrompts.CORE_SCHEMA_PROMPT) }
                })
            })
            put("contents", buildJsonArray {
                addJsonObject {
                    put("role", "user")
                    put("parts", partsArray)
                }
            })
            put("generationConfig", buildJsonObject {
                put("responseMimeType", "application/json")
            })
        }.toString()

        val model = ModelDefaults.gemini(settings.geminiModel)
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse"
        val httpReq = Request.Builder()
            .url(url)
            // API key đặt ở header để không lọt vào URL / log.
            .header("x-goog-api-key", settings.geminiApiKey.trim())
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val call = httpClient.newCall(httpReq)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string()?.take(240).orEmpty()
                    emit(AiStreamEvent.Failure("Gemini API lỗi ${response.code}: $err"))
                    return@flow
                }
                val reader: BufferedReader = response.body?.charStream()?.buffered() ?: run {
                    emit(AiStreamEvent.Failure("Phản hồi rỗng từ Gemini API."))
                    return@flow
                }

                val parser = StreamJsonParser()
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val current = line ?: continue
                    if (!current.startsWith("data:")) continue
                    val data = current.removePrefix("data:").trim()
                    if (data.isBlank() || data == "[DONE]") continue

                    val delta = extractGeminiTextDelta(data) ?: continue
                    emit(AiStreamEvent.TextDelta(delta))

                    val envelope = runCatching { parser.feedAndDecode(delta) }.getOrNull()
                    if (envelope != null) {
                        // Early Stream Abort: execute immediately without waiting for trailing SSE frames
                        call.cancel()
                        emit(AiStreamEvent.EnvelopeReady(envelope, earlyAborted = true))
                        return@flow
                    }
                }
                emit(AiStreamEvent.Failure("Không đọc được ActionEnvelope hợp lệ từ luồng Gemini."))
            }
        } catch (t: Throwable) {
            if (!call.isCanceled()) {
                emit(AiStreamEvent.Failure("Lỗi kết nối Gemini API: ${t.message}"))
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun extractGeminiTextDelta(rawSseJson: String): String? = runCatching {
        val root = MaiJson.parseToJsonElement(rawSseJson).jsonObject
        val candidates = root["candidates"]?.jsonArray ?: return null
        val first = candidates.firstOrNull()?.jsonObject ?: return null
        val parts = first["content"]?.jsonObject?.get("parts")?.jsonArray ?: return null
        parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
    }.getOrNull()
}
