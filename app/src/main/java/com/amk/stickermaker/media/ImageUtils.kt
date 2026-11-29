package com.amk.stickermaker.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import java.io.File
import java.io.FileOutputStream

object ImageUtils {

    const val STICKER_SIZE = 512
    const val TRAY_SIZE = 96

    fun resizeAndPad(source: Bitmap, targetSize: Int = STICKER_SIZE, padding: Int = 16): Bitmap {
        val availableSize = targetSize - (padding * 2)
        val srcWidth = source.width
        val srcHeight = source.height

        val scale = availableSize.toFloat() / maxOf(srcWidth, srcHeight)
        val dstWidth = (srcWidth * scale).toInt()
        val dstHeight = (srcHeight * scale).toInt()

        val scaled = Bitmap.createScaledBitmap(source, dstWidth, dstHeight, true)
        val output = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val left = (targetSize - dstWidth) / 2f
        val top = (targetSize - dstHeight) / 2f

        canvas.drawBitmap(scaled, left, top, null)
        return output
    }

    fun createTrayIcon(source: Bitmap): Bitmap {
        return resizeAndPad(source, TRAY_SIZE, padding = 4)
    }

    fun saveAsWebp(bitmap: Bitmap, outputFile: File, quality: Int = 85): Boolean {
        return try {
            outputFile.parentFile?.mkdirs()
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            FileOutputStream(outputFile).use { out ->
                bitmap.compress(format, quality, out)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun saveAsPng(bitmap: Bitmap, outputFile: File): Boolean {
        return try {
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun addTextOverlay(
        source: Bitmap,
        text: String,
        textColor: Int = Color.WHITE,
        strokeColor: Int = Color.BLACK,
        textSizeSp: Float = 42f,
        isBold: Boolean = true
    ): Bitmap {
        if (text.isBlank()) return source

        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            textSize = textSizeSp * 2f
            style = Paint.Style.STROKE
            strokeWidth = 10f
            typeface = if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textAlign = Paint.Align.CENTER
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = textSizeSp * 2f
            style = Paint.Style.FILL
            typeface = if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textAlign = Paint.Align.CENTER
        }

        val x = result.width / 2f
        val bounds = Rect()
        fillPaint.getTextBounds(text, 0, text.length, bounds)
        val y = result.height - bounds.height() - 30f

        canvas.drawText(text, x, y, strokePaint)
        canvas.drawText(text, x, y, fillPaint)

        return result
    }
}
