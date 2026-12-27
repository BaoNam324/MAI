package com.mai.agent.engine.vision

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Activity trong suốt xin người dùng đồng ý chia sẻ màn hình (MediaProjection).
 * Sau khi user bấm "Bắt đầu", kết quả được đưa vào [VisionForegroundService]
 * để giữ FGS mediaProjection và nạp projection vào [ScreenCaptureSession].
 */
class VisionCaptureActivity : ComponentActivity() {

    private val consentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, VisionForegroundService::class.java)
                .putExtra(VisionForegroundService.EXTRA_RESULT_CODE, result.resultCode)
                .putExtra(VisionForegroundService.EXTRA_RESULT_DATA, result.data)
            runCatching { ContextCompat.startForegroundService(this, serviceIntent) }
        } else {
            ScreenCaptureSession.onProjectionDenied()
        }
        finishQuietly()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ScreenCaptureSession.isReady) {
            ScreenCaptureSession.onAlreadyReady()
            finishQuietly()
            return
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager == null) {
            ScreenCaptureSession.onProjectionDenied()
            finishQuietly()
            return
        }
        // Android 14+ cho chọn "1 ứng dụng"; MAI cần thấy toàn màn hình để bấm đúng chỗ.
        val captureIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            manager.createScreenCaptureIntent()
        }
        consentLauncher.launch(captureIntent)
    }

    @Suppress("DEPRECATION")
    private fun finishQuietly() {
        finish()
        overridePendingTransition(0, 0)
    }
}
