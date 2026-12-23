package dev.davidhua.anishelf.ui

import android.graphics.Bitmap
import coil.size.Size
import coil.transform.Transformation

/**
 * TMDb 的 logo PNG 常有不对称的透明留白，看起来会“偏左/偏右”。
 * 这里把四周全透明的像素裁掉，再交给 Compose 居中显示。
 */
class TrimTransparentTransformation : Transformation {
    override val cacheKey: String = "trim-transparent-v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        if (input.config != Bitmap.Config.ARGB_8888) return input
        var left = input.width
        var top = input.height
        var right = -1
        var bottom = -1
        val stepX = (input.width / 200).coerceAtLeast(1)
        val stepY = (input.height / 200).coerceAtLeast(1)
        var y = 0
        while (y < input.height) {
            var x = 0
            while (x < input.width) {
                val alpha = (input.getPixel(x, y) ushr 24) and 0xFF
                if (alpha > 8) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
                x += stepX
            }
            y += stepY
        }
        if (right < left || bottom < top) return input
        val padding = 2
        left = (left - padding).coerceAtLeast(0)
        top = (top - padding).coerceAtLeast(0)
        right = (right + padding).coerceAtMost(input.width - 1)
        bottom = (bottom + padding).coerceAtMost(input.height - 1)
        val width = right - left + 1
        val height = bottom - top + 1
        if (width < input.width / 2) return input
        return Bitmap.createBitmap(input, left, top, width, height)
    }
}
