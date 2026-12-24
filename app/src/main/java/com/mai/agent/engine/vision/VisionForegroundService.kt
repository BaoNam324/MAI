package com.mai.agent.engine.vision

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.mai.agent.MainActivity
import com.mai.agent.R

/**
 * Foreground service giữ MediaProjection theo đúng chuẩn Android 14+:
 * user đồng ý trong [VisionCaptureActivity] -> service startForeground với
 * `mediaProjection` type -> `getMediaProjection()` -> nạp vào [ScreenCaptureSession].
 * Service tự tắt khi [ScreenCaptureSession.stop()] dừng projection.
 */
class VisionForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val data = extractResultData(intent)

        if (!startForegroundSafely()) {
            ScreenCaptureSession.onProjectionDenied()
            stopSelf()
            return START_NOT_STICKY
        }

        if (resultCode != Activity.RESULT_OK || data == null) {
            ScreenCaptureSession.onProjectionDenied()
            stopSelf()
            return START_NOT_STICKY
        }

        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        val projection = runCatching { manager?.getMediaProjection(resultCode, data) }.getOrNull()
        if (projection == null) {
            ScreenCaptureSession.onProjectionDenied()
            stopSelf()
            return START_NOT_STICKY
        }

        ScreenCaptureSession.onProjectionReady(projection)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun extractResultData(intent: Intent?): Intent? {
        if (intent == null) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
    }

    private fun startForegroundSafely(): Boolean = runCatching {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        true
    }.getOrDefault(false)

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MAI Vision",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Trạng thái chia sẻ màn hình tạm thời để MAI nhìn Canvas/Game"
                setSound(null, null)
            }
            manager?.createNotificationChannel(channel)
        }

        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mai_notification)
            .setContentTitle("MAI đang nhìn màn hình")
            .setContentText("Chế độ Vision tạm thời cho Canvas/Game. Tự tắt khi xong tác vụ.")
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentIntent)
            .build()
    }

    companion object {
        const val EXTRA_RESULT_CODE = "vision_result_code"
        const val EXTRA_RESULT_DATA = "vision_result_data"
        private const val CHANNEL_ID = "mai_vision_session"
        private const val NOTIFICATION_ID = 4103
    }
}
