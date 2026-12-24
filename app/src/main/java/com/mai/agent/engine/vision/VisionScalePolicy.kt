package com.mai.agent.engine.vision

import kotlin.math.max

/**
 * Chính sách thu nhỏ & nén ảnh Vision Fallback (thuần Kotlin, dễ unit test).
 *
 * Theo docs/NOTES.md: mọi ảnh chụp màn hình nên thu nhỏ cạnh dài về <= 1080px
 * và nén JPEG 70-80% để tiết kiệm RAM 4GB và băng thông API.
 */
object VisionScalePolicy {
    const val MAX_LONG_SIDE = 1080
    const val JPEG_QUALITY = 80

    /** Kích thước đích sau khi thu giữ (không phóng to ảnh nhỏ hơn). */
    fun targetSize(width: Int, height: Int, maxLongSide: Int = MAX_LONG_SIDE): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        val longest = max(width, height)
        if (longest <= maxLongSide) return width to height
        val scale = maxLongSide.toFloat() / longest
        val outWidth = (width * scale).toInt().coerceAtLeast(1)
        val outHeight = (height * scale).toInt().coerceAtLeast(1)
        return outWidth to outHeight
    }

    fun shouldDownscale(width: Int, height: Int, maxLongSide: Int = MAX_LONG_SIDE): Boolean =
        width > 0 && height > 0 && max(width, height) > maxLongSide
}
