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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Official Anthropic Claude API (Messages API) provider.
 * Contributed by DeepSeek, reviewed & integrated with StreamJsonParser Early Stream Abort.
 */
class ClaudeApiProvider(
    private val apiKeyProvider: () -> String,
    private val modelProvider: () -> String = { DEFAULT_MODEL },
    private val baseUrlProvider: () -> String = { DEFAULT_BASE_URL },
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build(),
) : AiProvider {

    override val id: String = "claude_api"
    override val displayName: String = "Anthropic Claude (Official API)"
    override val mode: ProviderMode = ProviderMode.OFFICIAL_API

    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        supportsNativeToolCalling = true,
        supportsStreaming = true,
        supportsVision = true,
    )

    override suspend fun isReady(): Boolean {
        val key = apiKeyProvider().trim()
        return key.isNotBlank() && key.startsWith("sk-ant-")
    }

    override fun streamActions(request: AiRequest): Flow<AiStreamEvent> = flow {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isBlank()) {
            emit(AiStreamEvent.Failure("Chưa cấu hình Claude API Key trong Cài đặt."))
            return@flow
        }

        val baseUrl = baseUrlProvider().trimEnd('/')
        if (baseUrl.isBlank()) {
            emit(AiStreamEvent.Failure("Chưa cấu hình Base URL cho Claude API."))
            return@flow
        }

        val model = ModelDefaults.claude(modelProvider())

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

        val payload = buildJsonObject {
            put("model", model)
            // Đủ chỗ cho cả phần suy luận lẫn JSON hành động.
            put("max_tokens", 8192)
            put("stream", true)
            // Không gửi temperature: các model Claude sau Opus 4.6 trả lỗi 400.
            put("system", SystemPrompts.CORE_SCHEMA_PROMPT)
            put("messages", buildJsonArray {
                addJsonObject {
                    put("role", "user")
                    if (request.screenshotJpegBytes != null) {
                        put("content", buildJsonArray {
                            addJsonObject {
                                put("type", "image")
                                put("source", buildJsonObject {
                                    put("type", "base64")
                                    put("media_type", "image/jpeg")
                                    put("data", Base64.encodeToString(request.screenshotJpegBytes, Base64.NO_WRAP))
                                })
                            }
                            addJsonObject {
                                put("type", "text")
                                put("text", userPrompt)
                            }
                        })
                    } else {
                        put("content", userPrompt)
                    }
                }
            })
        }.toString()

        val httpRequest = Request.Builder()
            .url("$baseUrl/messages")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("content-type", "application/json")
            .build()

        val call = httpClient.newCall(httpRequest)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = response.body?.string().orEmpty().take(300)
                    emit(AiStreamEvent.Failure("Claude API lỗi ${response.code}: $errorBody"))
                    return@flow
                }

                val reader = response.body?.charStream()?.buffered() ?: run {
                    emit(AiStreamEvent.Failure("Claude API trả về body rỗng."))
                    return@flow
                }

                val parser = StreamJsonParser()
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val current = line ?: continue
                    if (!current.startsWith("data:")) continue

                    val data = current.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue

                    val deltaText = extractClaudeDelta(data) ?: continue
                    emit(AiStreamEvent.TextDelta(deltaText))

                    val envelope = runCatching { parser.feedAndDecode(deltaText) }.getOrNull()
                    if (envelope != null) {
                        // True Early Stream Abort: cancel HTTP call immediately once JSON closes
                        call.cancel()
                        emit(AiStreamEvent.EnvelopeReady(envelope, earlyAborted = true))
                        return@flow
                    }
                }

                emit(AiStreamEvent.Failure("Không đọc được ActionEnvelope hợp lệ từ luồng Claude."))
            }
        } catch (e: Throwable) {
            if (!call.isCanceled()) {
                emit(
                    AiStreamEvent.Failure(
                        "Lỗi kết nối Claude API: ${e.message ?: e.javaClass.simpleName}",
                        recoverable = true,
                    ),
                )
            }
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        const val DEFAULT_MODEL = ModelDefaults.CLAUDE
        const val DEFAULT_BASE_URL = "https://api.anthropic.com/v1"

        internal fun extractClaudeDelta(rawSseJson: String): String? = runCatching {
            val eventJson = MaiJson.parseToJsonElement(rawSseJson).jsonObject
            if (eventJson["type"]?.jsonPrimitive?.contentOrNull != "content_block_delta") return null
            eventJson["delta"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
        }.getOrNull()
    }
}
