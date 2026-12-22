package com.mai.agent.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.mai.agent.MainActivity
import com.mai.agent.engine.AgentLoopCoordinator
import com.mai.agent.engine.AgentRunUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Điều phối vòng hội thoại giọng nói:
 * Nghe (SpeechRecognizer) -> Nén cây UI -> AI trả ActionEnvelope -> Thực thi
 * -> Đọc câu trả lời (TTS) -> Tự mở mic (continuous) hoặc dừng.
 *
 * Barge-in: chạm quả cầu khi MAI đang nói sẽ dừng TTS trong <50ms và mở mic lại.
 * Mọi trạng thái đều là StateFlow để overlay không cần tham chiếu View.
 */
class VoiceSessionController(
    private val context: Context,
    private val coordinator: AgentLoopCoordinator,
    private val prefs: VoicePreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val tts = MaiTtsEngine(context)
    private val speechEngine = VoiceSpeechEngine(context)
    private val smoother = RmsSmoother(alpha = 0.38f)

    private val _uiState = MutableStateFlow(VoiceUiState())
    val uiState: StateFlow<VoiceUiState> = _uiState.asStateFlow()

    private var sessionActive = false
    private var awaitingReply = false
    private var errorRestarts = 0
    private var restartJob: Job? = null
    private var speakJob: Job? = null

    private val speechListener = object : VoiceSpeechEngine.Listener {
        override fun onPartial(text: String) {
            if (text.isBlank()) return
            _uiState.update { it.copy(partialText = text) }
        }

        override fun onFinal(text: String) {
            scope.launch { handleFinal(text) }
        }

        override fun onError(message: String) {
            handleSpeechError(message)
        }

        override fun onRmsChanged(rms: Float) {
            val smoothed = smoother.smooth(rms)
            if (abs(_uiState.value.rms - smoothed) > 0.015f) {
                _uiState.update { it.copy(rms = smoothed) }
            }
        }
    }

    init {
        scope.launch {
            coordinator.uiState.collect { state -> onCoordinatorState(state) }
        }
    }

    fun startListening() {
        scope.launch {
            val settings = prefs.get()
            if (!settings.voiceEnabled) {
                _uiState.update {
                    it.copy(phase = VoicePhase.ERROR, statusText = "Trợ lý giọng nói đang tắt trong Cài đặt.")
                }
                return@launch
            }
            if (!hasMicPermission()) {
                requestMicViaActivity()
                _uiState.update {
                    it.copy(
                        phase = VoicePhase.ERROR,
                        statusText = "MAI cần quyền micro. Hãy cấp quyền rồi thử lại.",
                    )
                }
                return@launch
            }
            if (speechEngine.isListening) return@launch

            restartJob?.cancel()
            restartJob = null
            sessionActive = true
            awaitingReply = false
            smoother.reset()
            startVoiceService()
            _uiState.update {
                it.copy(
                    phase = VoicePhase.LISTENING,
                    partialText = "",
                    statusText = "Đang nghe...",
                    rms = 0f,
                )
            }
            haptic(18L)
            speechEngine.start(speechListener)
        }
    }

    fun stopSession() {
        sessionActive = false
        awaitingReply = false
        restartJob?.cancel()
        restartJob = null
        speakJob?.cancel()
        speakJob = null
        tts.stop()
        speechEngine.stop()
        stopVoiceService()
        _uiState.update {
            it.copy(
                phase = VoicePhase.IDLE,
                rms = 0f,
                partialText = "",
                statusText = VoiceUiState.DEFAULT_STATUS,
            )
        }
    }

    /** Chạm quả cầu: Idle -> nghe; Listening -> dừng; Speaking -> barge-in. */
    fun toggleByOrbTap() {
        when (_uiState.value.phase) {
            VoicePhase.LISTENING -> stopSession()
            VoicePhase.SPEAKING -> interruptSpeaking()
            else -> startListening()
        }
    }

    /** Barge-in: dừng TTS ngay và mở mic lại, không hủy tác vụ đang chạy. */
    fun interruptSpeaking() {
        scope.launch {
            if (_uiState.value.phase != VoicePhase.SPEAKING) return@launch
            speakJob?.cancel()
            speakJob = null
            tts.stop()
            haptic(24L)
            startListening()
        }
    }

    /** Gửi lệnh chữ từ thanh nhập nổi; vẫn đọc câu trả lời nếu bật TTS. */
    fun submitTextCommand(raw: String) {
        val command = raw.trim()
        if (command.isEmpty()) return
        scope.launch {
            sessionActive = false
            awaitingReply = true
            _uiState.update {
                it.copy(
                    phase = VoicePhase.THINKING,
                    partialText = command,
                    statusText = "Đang xử lý lệnh...",
                )
            }
            coordinator.runGoal(command)
        }
    }

    /** Dừng khẩn cấp cả giọng nói và vòng lặp Zero-ADB. */
    fun emergencyStopAll() {
        scope.launch {
            coordinator.emergencyStop()
            stopSession()
            haptic(36L)
            _uiState.update {
                it.copy(phase = VoicePhase.ERROR, statusText = "Đã dừng khẩn cấp.")
            }
            delay(1_500L)
            if (_uiState.value.phase == VoicePhase.ERROR &&
                _uiState.value.statusText == "Đã dừng khẩn cấp."
            ) {
                _uiState.update {
                    it.copy(phase = VoicePhase.IDLE, statusText = VoiceUiState.DEFAULT_STATUS)
                }
            }
        }
    }

    /** Nghe thử giọng đọc trong Settings (không mở mic). */
    fun speakTest() {
        scope.launch {
            val settings = prefs.get()
            if (!settings.voiceEnabled) return@launch
            if (_uiState.value.isActive) return@launch
            val ok = tts.speak(
                "Xin chào, tôi là MAI. Tôi sẵn sàng điều khiển điện thoại cho bạn.",
                settings.speechRate,
            )
            if (!ok) {
                _uiState.update {
                    it.copy(statusText = "Máy chưa có giọng đọc tiếng Việt. Hãy cài Google TTS.")
                }
            }
        }
    }

    fun reloadPreferences() {
        prefs.reload()
    }

    fun release() {
        stopSession()
        tts.release()
    }

    private suspend fun handleFinal(raw: String) {
        if (!sessionActive) return
        val command = VoiceCommandNormalizer.normalize(raw)
        if (command.isBlank()) {
            if (prefs.get().continuousMode) scheduleRestart(450L) else stopSession()
            return
        }

        speechEngine.stop()
        errorRestarts = 0
        awaitingReply = true
        _uiState.update {
            it.copy(
                partialText = command,
                phase = VoicePhase.THINKING,
                statusText = "Đã nghe: \"$command\". Đang xử lý...",
            )
        }
        coordinator.runGoal(command)
    }

    private fun handleSpeechError(message: String) {
        scope.launch {
            if (!sessionActive) return@launch
            errorRestarts += 1
            val settings = prefs.get()
            if (settings.continuousMode && errorRestarts <= 2) {
                _uiState.update {
                    it.copy(statusText = "$message Đang mở lại mic...")
                }
                scheduleRestart(700L)
                return@launch
            }

            speechEngine.stop()
            stopVoiceService()
            sessionActive = false
            _uiState.update {
                it.copy(phase = VoicePhase.ERROR, statusText = message, rms = 0f)
            }
            delay(2_000L)
            if (_uiState.value.phase == VoicePhase.ERROR) {
                _uiState.update {
                    it.copy(phase = VoicePhase.IDLE, statusText = VoiceUiState.DEFAULT_STATUS)
                }
            }
        }
    }

    private fun onCoordinatorState(state: AgentRunUiState) {
        if (!awaitingReply) return
        when (state) {
            is AgentRunUiState.Working -> _uiState.update {
                it.copy(phase = VoicePhase.THINKING, statusText = state.statusText)
            }

            is AgentRunUiState.Completed -> {
                awaitingReply = false
                speakReply(
                    text = state.reply,
                    restartAfter = prefs.get().continuousMode && sessionActive,
                    endPhase = VoicePhase.IDLE,
                )
            }

            is AgentRunUiState.NeedsUser -> {
                awaitingReply = false
                speakReply(
                    text = state.question,
                    restartAfter = false,
                    endPhase = VoicePhase.NEEDS_USER,
                )
            }

            is AgentRunUiState.Failed -> {
                awaitingReply = false
                speakReply(
                    text = state.error,
                    restartAfter = false,
                    endPhase = VoicePhase.ERROR,
                )
            }

            AgentRunUiState.Idle -> Unit
        }
    }

    private fun speakReply(text: String, restartAfter: Boolean, endPhase: VoicePhase) {
        val clean = text.trim()
        _uiState.update { it.copy(lastReply = clean) }

        if (!prefs.get().speakReplies || clean.isEmpty()) {
            if (restartAfter) scheduleRestart(300L) else finishSession(clean, endPhase)
            return
        }

        speakJob?.cancel()
        speakJob = scope.launch {
            _uiState.update {
                it.copy(phase = VoicePhase.SPEAKING, statusText = "MAI đang nói...")
            }
            val ok = try {
                tts.speak(clean, prefs.get().speechRate)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                false
            }
            if (!ok) {
                _uiState.update { it.copy(statusText = clean) }
            }
            if (restartAfter && sessionActive) {
                scheduleRestart(350L)
            } else {
                finishSession(clean, endPhase)
            }
        }
    }

    private fun finishSession(text: String, phase: VoicePhase) {
        sessionActive = false
        awaitingReply = false
        restartJob?.cancel()
        restartJob = null
        speechEngine.stop()
        stopVoiceService()
        tts.stop()
        _uiState.update {
            it.copy(
                phase = phase,
                statusText = text,
                rms = 0f,
                partialText = "",
            )
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(delayMs)
            if (!sessionActive) return@launch
            if (!prefs.get().continuousMode) {
                stopSession()
                return@launch
            }
            startListening()
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun requestMicViaActivity() {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_REQUEST_MIC, true)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun startVoiceService() {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, VoiceForegroundService::class.java)
                    .setAction(VoiceForegroundService.ACTION_START),
            )
        }
    }

    private fun stopVoiceService() {
        runCatching {
            context.stopService(Intent(context, VoiceForegroundService::class.java))
        }
    }

    private fun haptic(millis: Long) {
        if (!prefs.get().hapticsEnabled) return
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
        }
        if (vibrator == null) return
        runCatching {
            vibrator.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
