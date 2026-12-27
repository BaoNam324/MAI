package com.mai.agent.engine.vision

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Session chụp màn hình dùng MediaProjection, gắn với 1 lượt chạy của AgentLoopCoordinator:
 *
 * 1) `requestProjection(context)` mở [VisionCaptureActivity] xin người dùng đồng ý.
 * 2) [VisionForegroundService] giữ FGS type mediaProjection rồi nạp projection vào đây.
 * 3) `capture()` lấy frame mới nhất từ MỘT VirtualDisplay dùng chung cả phiên
 *    (Android 14+ chỉ cho gọi createVirtualDisplay 1 lần trên mỗi MediaProjection),
 *    nén JPEG 80% trên Dispatchers.Default, trả về bytes.
 * 4) `stop()` giải phóng projection + FGS khi lượt chạy kết thúc (finally).
 *
 * Ảnh chỉ tồn tại trong RAM của lượt chạy và chỉ được gửi tới Provider đang cấu hình.
 */
object ScreenCaptureSession {

    private const val CONSENT_TIMEOUT_MS = 120_000L
    private const val FIRST_FRAME_TIMEOUT_MS = 3_000L

    /** Bảo vệ display / reader / frame. `awaitNanos` nhả khóa nên stop() không bị chặn. */
    private val frameLock = ReentrantLock()
    private val frameArrived = frameLock.newCondition()
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var latestImage: Image? = null
    private var frameThread: HandlerThread? = null

    @Volatile
    private var projection: MediaProjection? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var permissionDeferred: CompletableDeferred<Boolean>? = null

    val isReady: Boolean
        get() = projection != null

    /**
     * Xin quyền chia sẻ màn hình. Treo coroutine cho tới khi người dùng đồng ý
     * (hoặc từ chối / timeout). Trả về true khi projection đã sẵn sàng để capture.
     */
    suspend fun requestProjection(context: Context): Boolean {
        stopProjection()
        val contextApp = context.applicationContext
        appContext = contextApp

        val deferred = CompletableDeferred<Boolean>()
        permissionDeferred = deferred
        val intent = Intent(contextApp, VisionCaptureActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val launched = runCatching { contextApp.startActivity(intent) }.isSuccess
        if (!launched) {
            permissionDeferred = null
            return false
        }
        val granted = withTimeoutOrNull(CONSENT_TIMEOUT_MS) { deferred.await() } ?: false
        permissionDeferred = null
        return granted
    }

    /** Nạp projection mới (do [VisionForegroundService] tạo sau khi user đồng ý). */
    fun onProjectionReady(newProjection: MediaProjection) {
        stopProjection()
        projection = newProjection
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                // Người dùng thu hồi từ thanh trạng thái. Callback của phiên cũ có thể
                // đến muộn nên chỉ dọn khi đúng là projection này.
                if (projection === newProjection) stopProjection()
            }
        }
        runCatching {
            newProjection.registerCallback(callback, Handler(Looper.getMainLooper()))
        }
        permissionDeferred?.complete(true)
    }

    fun onProjectionDenied() {
        permissionDeferred?.complete(false)
    }

    /** Trường hợp activity mở lại khi projection còn sống: chỉ confirm lại. */
    fun onAlreadyReady() {
        permissionDeferred?.complete(true)
    }

    /**
     * Chụp 1 frame màn hình, nén JPEG theo [VisionScalePolicy].
     * Trả về null khi chưa có projection hoặc capture thất bại.
     */
    suspend fun capture(): ByteArray? {
        val activeProjection = projection ?: return null
        val context = appContext ?: return null
        return withContext(Dispatchers.Default) {
            runCatching { captureInternal(activeProjection, context) }.getOrNull()
        }
    }

    /** Giải phóng toàn bộ session; gọi trong `finally` của lượt chạy. */
    fun stop() {
        stopProjection()
        permissionDeferred = null
    }

    private fun stopProjection() {
        val active = frameLock.withLock {
            val current = projection
            projection = null
            releaseDisplayLocked()
            frameArrived.signalAll()
            current
        }
        // Chỉ tắt FGS khi thật sự có projection cũ đang sống;
        // tránh giết service vừa start trong onProjectionReady().
        if (active != null) {
            runCatching { active.stop() }
            appContext?.let { contextApp ->
                runCatching {
                    contextApp.stopService(Intent(contextApp, VisionForegroundService::class.java))
                }
            }
        }
    }

    private fun captureInternal(activeProjection: MediaProjection, context: Context): ByteArray? {
        val (screenWidth, screenHeight) = realDisplaySize(context)
        if (screenWidth <= 0 || screenHeight <= 0) return null

        val (outWidth, outHeight) = VisionScalePolicy.targetSize(screenWidth, screenHeight)
        if (outWidth <= 0 || outHeight <= 0) return null

        val density = context.resources.displayMetrics.densityDpi
        val bitmap = frameLock.withLock {
            if (projection !== activeProjection) return null
            ensureDisplayLocked(activeProjection, outWidth, outHeight, density)
            var remaining = TimeUnit.MILLISECONDS.toNanos(FIRST_FRAME_TIMEOUT_MS)
            while (latestImage == null && projection === activeProjection && remaining > 0L) {
                remaining = frameArrived.awaitNanos(remaining)
            }
            latestImage?.let { imageToBitmap(it) }
        } ?: return null

        return ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, VisionScalePolicy.JPEG_QUALITY, output)
            bitmap.recycle()
            output.toByteArray()
        }
    }

    private fun ensureDisplayLocked(active: MediaProjection, width: Int, height: Int, density: Int) {
        val current = reader
        if (virtualDisplay != null && current != null && current.width == width && current.height == height) return

        val thread = frameThread ?: HandlerThread("mai-vision").also {
            it.start()
            frameThread = it
        }
        val handler = Handler(thread.looper)
        val next = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        next.setOnImageAvailableListener({ onFrame(it) }, handler)

        current?.setOnImageAvailableListener(null, null)
        latestImage?.close()
        latestImage = null
        reader = next

        val display = virtualDisplay
        if (display == null) {
            // Thứ tự tham số: (name, width, height, densityDpi, flags, surface, callback, handler).
            virtualDisplay = active.createVirtualDisplay(
                "mai-vision-capture",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                next.surface,
                null,
                handler,
            )
        } else {
            // Xoay màn hình: đổi kích thước display cũ thay vì tạo display mới.
            display.resize(width, height, density)
            display.setSurface(next.surface)
        }
        current?.close()
    }

    /** Luôn giữ lại frame mới nhất; màn hình đứng yên thì frame cũ vẫn đúng. */
    private fun onFrame(source: ImageReader) {
        frameLock.withLock {
            if (source !== reader) return
            val next = runCatching { source.acquireLatestImage() }.getOrNull() ?: return
            latestImage?.close()
            latestImage = next
            frameArrived.signalAll()
        }
    }

    private fun releaseDisplayLocked() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        reader?.setOnImageAvailableListener(null, null)
        runCatching { latestImage?.close() }
        latestImage = null
        runCatching { reader?.close() }
        reader = null
        frameThread?.quitSafely()
        frameThread = null
    }

    private fun realDisplaySize(context: Context): Pair<Int, Int> {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager?.currentWindowMetrics?.bounds
            if (bounds != null && !bounds.isEmpty) {
                bounds.width() to bounds.height()
            } else {
                displayMetricsSize(context)
            }
        } else {
            @Suppress("DEPRECATION")
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager?.defaultDisplay?.getRealMetrics(metrics)
            if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
                metrics.widthPixels to metrics.heightPixels
            } else {
                displayMetricsSize(context)
            }
        }
    }

    private fun displayMetricsSize(context: Context): Pair<Int, Int> {
        val metrics = context.resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    /**
     * Chuyển [Image] (PixelFormat.RGBA_8888 từ ImageReader) sang Bitmap ARGB_8888.
     *
     * `androidx.core.graphics.toBitmap()` KHÔNG tồn tại cho `android.media.Image`
     * nên phải tự đọc từng điểm ảnh. Cũng không thể dùng `copyPixelsFromBuffer()`
     * trực tiếp: buffer là thứ tự byte RGBA còn Bitmap ARGB_8888 trên little-endian
     * mong đợi B,G,R,A — copy thẳng sẽ làm đảo kênh đỏ và lam.
     */
    private fun imageToBitmap(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val width = image.width
        val height = image.height
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (width <= 0 || height <= 0 || pixelStride < 4 || rowStride <= 0) return null

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val buffer = plane.buffer
        buffer.rewind()

        val rowBytes = ByteArray(rowStride)
        val rowPixels = IntArray(width)
        for (y in 0 until height) {
            val readable = minOf(rowStride, buffer.remaining())
            if (readable < pixelStride) break
            buffer.get(rowBytes, 0, readable)
            for (x in 0 until width) {
                val offset = x * pixelStride
                if (offset + 3 >= readable) break
                val r = rowBytes[offset].toInt() and 0xFF
                val g = rowBytes[offset + 1].toInt() and 0xFF
                val b = rowBytes[offset + 2].toInt() and 0xFF
                val a = rowBytes[offset + 3].toInt() and 0xFF
                rowPixels[x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            bitmap.setPixels(rowPixels, 0, width, 0, y, width, 1)
        }
        return bitmap
    }

}
