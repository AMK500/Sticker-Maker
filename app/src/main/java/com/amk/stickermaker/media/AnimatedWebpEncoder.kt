package com.amk.stickermaker.media

import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object AnimatedWebpEncoder {

    /**
     * Encodes a list of 512x512 Bitmaps into a standard Animated WebP file compatible with WhatsApp.
     * WhatsApp animated sticker specifications:
     * - Canvas size: exactly 512x512
     * - File size: strictly < 500 KB
     * - Infinite loop
     */
    fun encode(
        frames: List<Bitmap>,
        outputFile: File,
        frameDurationMs: Int = 100,
        quality: Int = 70
    ): Boolean {
        if (frames.isEmpty()) return false

        try {
            outputFile.parentFile?.mkdirs()
            val canvasWidth = 512
            val canvasHeight = 512

            val compressedFrames = mutableListOf<ByteArray>()

            // Compress each frame to lossy WebP
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }

            for (frame in frames) {
                val bos = ByteArrayOutputStream()
                val resized = if (frame.width != canvasWidth || frame.height != canvasHeight) {
                    ImageUtils.resizeAndPad(frame, canvasWidth)
                } else {
                    frame
                }
                resized.compress(format, quality, bos)
                compressedFrames.add(bos.toByteArray())
            }

            // Assemble into Animated WebP RIFF container
            val animStream = ByteArrayOutputStream()

            // Check if any frame contains transparency (ALPH or VP8L)
            val hasAlpha = compressedFrames.any { frameBytes ->
                val subChunks = extractWebpPayload(frameBytes)
                subChunks.any { chunk ->
                    val fourCC = String(chunk, 0, 4, Charsets.US_ASCII)
                    fourCC == "ALPH" || fourCC == "VP8L"
                }
            }

            // 1. VP8X chunk
            animStream.write("VP8X".toByteArray(Charsets.US_ASCII))
            animStream.writeInt32LE(10) // Chunk size: 10 bytes
            // Flags: bit 1 = animation (0x02), bit 4 = alpha (0x10)
            val flags = if (hasAlpha) 0x12 else 0x02
            animStream.write(flags)
            animStream.write(0x00) // Reserved (3 bytes)
            animStream.write(0x00)
            animStream.write(0x00)
            // Canvas Width - 1 (3 bytes)
            animStream.writeInt24LE(canvasWidth - 1)
            // Canvas Height - 1 (3 bytes)
            animStream.writeInt24LE(canvasHeight - 1)

            // 2. ANIM chunk
            animStream.write("ANIM".toByteArray(Charsets.US_ASCII))
            animStream.writeInt32LE(6) // Chunk size: 6 bytes
            animStream.writeInt32LE(0) // Background color: transparent RGBA (0)
            animStream.writeInt16LE(0) // Loop count: 0 (infinite)

            // 3. ANMF chunks for each frame
            for (frameBytes in compressedFrames) {
                val frameSubChunks = extractWebpPayload(frameBytes)
                if (frameSubChunks.isEmpty()) continue

                val anmfPayload = ByteArrayOutputStream()
                // Frame X, Y (3 bytes each)
                anmfPayload.writeInt24LE(0)
                anmfPayload.writeInt24LE(0)
                // Frame Width - 1, Height - 1 (3 bytes each)
                anmfPayload.writeInt24LE(canvasWidth - 1)
                anmfPayload.writeInt24LE(canvasHeight - 1)
                // Frame Duration in ms (3 bytes)
                anmfPayload.writeInt24LE(frameDurationMs)
                // Flags: 0x02 = do not blend (overwrite canvas), dispose = 0 (do not dispose)
                anmfPayload.write(0x02)

                // Write the extracted sub-chunks (ALPH, VP8/VP8L)
                for (chunk in frameSubChunks) {
                    anmfPayload.write(chunk)
                }

                val anmfBytes = anmfPayload.toByteArray()
                animStream.write("ANMF".toByteArray(Charsets.US_ASCII))
                animStream.writeInt32LE(anmfBytes.size)
                animStream.write(anmfBytes)
                // Padding byte if chunk size is odd
                if (anmfBytes.size % 2 != 0) {
                    animStream.write(0x00)
                }
            }

            val bodyBytes = animStream.toByteArray()
            val totalFileSize = 4 + 4 + 4 + bodyBytes.size // 'RIFF' + size + 'WEBP' + body

            FileOutputStream(outputFile).use { fos ->
                fos.write("RIFF".toByteArray(Charsets.US_ASCII))
                fos.writeInt32LE(totalFileSize - 8)
                fos.write("WEBP".toByteArray(Charsets.US_ASCII))
                fos.write(bodyBytes)
            }

            return outputFile.exists() && outputFile.length() > 0
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        }
    }

    /**
     * Extracts sub-chunks (such as ALPH, VP8, VP8L) from a standalone WebP file
     */
    private fun extractWebpPayload(webpBytes: ByteArray): List<ByteArray> {
        val result = mutableListOf<ByteArray>()
        if (webpBytes.size < 12) return result

        val magic = String(webpBytes, 0, 4, Charsets.US_ASCII)
        val format = String(webpBytes, 8, 4, Charsets.US_ASCII)
        if (magic != "RIFF" || format != "WEBP") return result

        var offset = 12
        while (offset + 8 <= webpBytes.size) {
            val chunkFourCC = String(webpBytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = readInt32LE(webpBytes, offset + 4)
            val chunkHeaderAndDataLength = 8 + chunkSize
            val padding = if (chunkSize % 2 != 0) 1 else 0

            if (offset + chunkHeaderAndDataLength > webpBytes.size) break

            // We only keep ALPH, VP8, and VP8L chunks inside the ANMF frame
            if (chunkFourCC == "VP8 " || chunkFourCC == "VP8L" || chunkFourCC == "ALPH") {
                val chunkBytes = ByteArray(chunkHeaderAndDataLength + padding)
                System.arraycopy(webpBytes, offset, chunkBytes, 0, chunkHeaderAndDataLength)
                result.add(chunkBytes)
            }

            offset += chunkHeaderAndDataLength + padding
        }

        return result
    }

    private fun ByteArrayOutputStream.writeInt16LE(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeInt24LE(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeInt32LE(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }

    private fun FileOutputStream.writeInt32LE(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }

    private fun readInt32LE(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }
}
