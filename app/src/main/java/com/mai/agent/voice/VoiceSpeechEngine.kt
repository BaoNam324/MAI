package com.mai.agent.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Bọc SpeechRecognizer tiếng Việt + RMS thời gian thực.
 *
 * Khác với nhiều app, MAI dùng `RecognitionListener.onRmsChanged` (có sẵn từ API 13)
 * thay vì mở một AudioRecord song song — vừa tiết kiệm pin, vừa tránh tranh chấp mic
 * trên máy RAM 4GB. Nếu engine không hỗ trợ RMS, quả cầu vẫn thở bình thường.
 */
class VoiceSpeechEngine(private val context: Context) {

    interface Listener {
        fun onPartial(text: String)
        fun onFinal(text: String)
        fun onError(message: String)
        fun onRmsChanged(rms: Float)
    }

    private var recognizer: SpeechRecognizer? = null
    private var listenerRef: Listener? = null

    @Volatile
    var isListening: Boolean = false
        private set

    fun start(listener: Listener) {
        stopInternal(destroy = true)
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            listener.onError("Máy không có dịch vụ nhận dạng giọng nói. Hãy cài Google hoặc dùng nhập chữ.")
            return
        }

        listenerRef = listener
        val newRecognizer = runCatching {
            SpeechRecognizer.createSpeechRecognizer(context)
        }.getOrNull()
        if (newRecognizer == null) {
            listenerRef = null
            listener.onError("Không thể khởi động nhận dạng giọng nói.")
            return
        }

        recognizer = newRecognizer
        newRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rms: Float) {
                listenerRef?.onRmsChanged(RmsNormalizer.normalize(rms))
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                val current = listenerRef ?: return
                isListening = false
                listenerRef = null
                current.onError(messageFor(error))
            }

            override fun onResults(results: Bundle?) {
                val current = listenerRef ?: return
                val text = firstResult(results)
                isListening = false
                listenerRef = null
                current.onFinal(text)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                listenerRef?.onPartial(firstResult(partialResults))
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
        }

        val started = runCatching {
            newRecognizer.startListening(intent)
            true
        }.getOrDefault(false)
        if (!started) {
            listenerRef?.onError("Không thể bắt đầu nghe. Hãy thử lại.")
            listenerRef = null
            stopInternal(destroy = true)
            return
        }
        isListening = true
    }

    fun stop() {
        stopInternal(destroy = true)
    }

    private fun stopInternal(destroy: Boolean) {
        isListening = false
        listenerRef = null
        val active = recognizer
        recognizer = null
        if (active != null) {
            runCatching { active.cancel() }
            if (destroy) runCatching { active.destroy() }
        }
    }

    private fun firstResult(bundle: Bundle?): String {
        if (bundle == null) return ""
        val values = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        return values?.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }

    private fun messageFor(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH -> "Không nghe rõ, bạn nói lại nhé."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Không có giọng nói. Hãy chạm để nói lại."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "MAI cần quyền micro để nghe."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Lỗi mạng khi nhận dạng giọng nói. Thử lại sau."
        SpeechRecognizer.ERROR_AUDIO -> "Lỗi âm thanh, không thể nghe."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Dịch vụ nhận dạng đang bận, thử lại."
        SpeechRecognizer.ERROR_SERVER -> "Dịch vụ nhận dạng lỗi, thử lại."
        else -> "Lỗi nhận dạng giọng nói ($error)."
    }
}
