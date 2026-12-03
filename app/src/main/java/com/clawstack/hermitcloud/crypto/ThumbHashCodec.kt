package com.clawstack.hermitcloud.crypto

import android.graphics.Bitmap
import kotlin.math.roundToInt

/**
 * Compact 27-byte (36-char Base64) 3x3 RGB placeholder codec stored inside Layer-1 `privateExif`.
 * Matches `HermitCloud/src/lib/media/thumbHash.ts` cell-for-cell.
 */
object ThumbHashCodec {
    private const val CELL_GRID_BYTES = 27 // 3 * 3 * 3 RGB bytes

    fun encodeFromArgbPixels(argbPixels: IntArray, width: Int, height: Int): String {
        if (width <= 0 || height <= 0 || argbPixels.size < width * height) return ""
        val grid = ByteArray(CELL_GRID_BYTES)

        for (gy in 0 until 3) {
            val yStart = (gy * height) / 3
            val yEnd = maxOf(yStart + 1, ((gy + 1) * height) / 3)
            for (gx in 0 until 3) {
                val xStart = (gx * width) / 3
                val xEnd = maxOf(xStart + 1, ((gx + 1) * width) / 3)

                var rSum = 0L
                var gSum = 0L
                var bSum = 0L
                var count = 0L

                var y = yStart
                while (y < yEnd && y < height) {
                    var x = xStart
                    while (x < xEnd && x < width) {
                        val px = argbPixels[y * width + x]
                        rSum += (px ushr 16) and 0xFF
                        gSum += (px ushr 8) and 0xFF
                        bSum += px and 0xFF
                        count += 1L
                        x++
                    }
                    y++
                }

                val cellIdx = (gy * 3 + gx) * 3
                grid[cellIdx] = (if (count > 0) (rSum.toDouble() / count).roundToInt() else 24).coerceIn(0, 255).toByte()
                grid[cellIdx + 1] = (if (count > 0) (gSum.toDouble() / count).roundToInt() else 32).coerceIn(0, 255).toByte()
                grid[cellIdx + 2] = (if (count > 0) (bSum.toDouble() / count).roundToInt() else 40).coerceIn(0, 255).toByte()
            }
        }
        return ShellCryptionEngine.base64Encode(grid)
    }

    fun encodeFromBitmap(bitmap: Bitmap): String {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return ""
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return encodeFromArgbPixels(pixels, w, h)
    }

    fun decodeToArgbCells(hashB64: String?): IntArray? {
        if (hashB64.isNullOrBlank()) return null
        val bytes = try {
            ShellCryptionEngine.base64Decode(hashB64)
        } catch (_: Exception) {
            return null
        }
        if (bytes.size != CELL_GRID_BYTES) return null

        val cells = IntArray(9)
        for (i in 0 until 9) {
            val r = bytes[i * 3].toInt() and 0xFF
            val g = bytes[i * 3 + 1].toInt() and 0xFF
            val b = bytes[i * 3 + 2].toInt() and 0xFF
            cells[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return cells
    }

    fun decodeToSmoothBitmap(hashB64: String?, targetSize: Int = 24): Bitmap? {
        val cells = decodeToArgbCells(hashB64) ?: return null
        val tiny = Bitmap.createBitmap(3, 3, Bitmap.Config.ARGB_8888)
        tiny.setPixels(cells, 0, 3, 0, 0, 3, 3)
        return if (targetSize > 3) {
            Bitmap.createScaledBitmap(tiny, targetSize, targetSize, true)
        } else {
            tiny
        }
    }
}
