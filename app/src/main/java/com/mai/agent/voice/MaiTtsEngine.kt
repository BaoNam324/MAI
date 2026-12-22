package com.mai.agent.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * TTS đa nguồn cho MAI: ưu tiên giọng tiếng Việt trên thiết bị
 * (Google TTS/Samsung/OPPO...), tự hạ cấp về locale mặc định nếu thiếu dữ liệu.
 *
 * Luôn khởi tạo và speak trên Main Thread; mọi callback đều resume suspend caller.
 * `speak` trả về true nếu utterance phát xong, false nếu lỗi/không có engine.
 */
class MaiTtsEngine(private val context: Context) {

    private var engine: TextToSpeech? = null
    private var initWaiter: CompletableDeferred<Boolean>? = null

    @Volatile
    private var ready = false

    @Volatile
    private var usingFallbackLocale = false

    val isReady: Boolean get() = ready

    val isUsingFallbackLocale: Boolean get() = usingFallbackLocale

    private fun ensureEngine(): TextToSpeech? {
        engine?.let { return it }
        val deferred = CompletableDeferred<Boolean>()
        initWaiter = deferred
        val created = runCatching {
            TextToSpeech(context.applicationContext) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (ready) {
                    val createdEngine = engine
                    if (createdEngine != null) {
                        val langResult = createdEngine.setLanguage(Locale.forLanguageTag("vi-VN"))
                        usingFallbackLocale =
                            langResult == TextToSpeech.LANG_MISSING_DATA ||
                            langResult == TextToSpeech.LANG_NOT_SUPPORTED
                        if (usingFallbackLocale) {
                            createdEngine.setLanguage(Locale.getDefault())
                        }
                        chooseVietnameseVoice(createdEngine)
                    }
                }
                deferred.complete(ready)
            }
        }.getOrNull() ?: return null
        engine = created
        return created
    }

    private fun chooseVietnameseVoice(target: TextToSpeech) {
        runCatching {
            val voices = target.voices ?: return
            val vietnamese = voices.filter { it.locale.language == "vi" }
            val preferred = vietnamese.firstOrNull { !it.isNetworkConnectionRequired }
                ?: vietnamese.firstOrNull()
                ?: return
            target.voice = preferred
        }
    }

    suspend fun speak(text: String, rate: Float = 1.0f): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val target = ensureEngine() ?: return false
        val initialized = withTimeoutOrNull(4_000L) {
            initWaiter?.await() ?: ready
        } ?: false
        if (!initialized || !ready) return false

        target.setSpeechRate(rate.coerceIn(0.6f, 1.6f))
        target.setPitch(1.0f)

        return suspendCancellableCoroutine { cont ->
            val id = "mai-${System.nanoTime()}"
            cont.invokeOnCancellation { runCatching { target.stop() } }

            target.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == id && cont.isActive) cont.resume(true)
                }

                @Deprecated("Deprecated in Android API")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == id && cont.isActive) cont.resume(false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId == id && cont.isActive) cont.resume(false)
                }
            })

            val result = target.speak(clean, TextToSpeech.QUEUE_FLUSH, Bundle(), id)
            if (result != TextToSpeech.SUCCESS && cont.isActive) {
                cont.resume(false)
            }
        }
    }

    fun stop() {
        runCatching { engine?.stop() }
    }

    fun release() {
        runCatching {
            engine?.stop()
            engine?.shutdown()
        }
        engine = null
        ready = false
        initWaiter = null
    }
}
