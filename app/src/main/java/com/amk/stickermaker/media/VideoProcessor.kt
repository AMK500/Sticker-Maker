package com.amk.stickermaker.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

object VideoProcessor {

    data class VideoInfo(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val hasAudio: Boolean,
        val rotation: Int
    )

    fun getVideoInfo(context: Context, videoUri: Uri): VideoInfo {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, videoUri)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val widthStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val heightStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            val rotationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            val hasAudioStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)

            VideoInfo(
                durationMs = durationStr?.toLongOrNull() ?: 0L,
                width = widthStr?.toIntOrNull() ?: 0,
                height = heightStr?.toIntOrNull() ?: 0,
                hasAudio = hasAudioStr == "yes",
                rotation = rotationStr?.toIntOrNull() ?: 0
            )
        } catch (e: Exception) {
            VideoInfo(0L, 0, 0, false, 0)
        } finally {
            retriever.release()
        }
    }

    /**
     * Trims video and keeps original audio track.
     * Uses Android MediaExtractor and MediaMuxer for lightning fast, lossless trimming.
     */
    suspend fun trimVideoWithAudio(
        context: Context,
        inputUri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        includeAudio: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()

            extractor.setDataSource(context, inputUri, null)
            val trackCount = extractor.trackCount

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val indexMap = HashMap<Int, Int>()

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""

                if (mime.startsWith("video/")) {
                    val dstIndex = muxer.addTrack(format)
                    indexMap[i] = dstIndex
                } else if (mime.startsWith("audio/") && includeAudio) {
                    val dstIndex = muxer.addTrack(format)
                    indexMap[i] = dstIndex
                }
            }

            muxer.start()

            val bufferSize = 1024 * 1024 // 1MB buffer
            val buffer = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            val startUs = startMs * 1000L
            val endUs = endMs * 1000L

            for (i in 0 until trackCount) {
                if (!indexMap.containsKey(i)) continue

                extractor.unselectTrack(i)
                extractor.selectTrack(i)
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                val dstTrack = indexMap[i]!!

                while (true) {
                    val sampleTrack = extractor.sampleTrackIndex
                    if (sampleTrack == -1) break
                    if (sampleTrack != i) {
                        extractor.advance()
                        continue
                    }

                    val presentationTimeUs = extractor.sampleTime
                    if (presentationTimeUs > endUs) break

                    if (presentationTimeUs >= startUs) {
                        bufferInfo.offset = 0
                        bufferInfo.size = extractor.readSampleData(buffer, 0)
                        if (bufferInfo.size < 0) break

                        bufferInfo.presentationTimeUs = presentationTimeUs - startUs
                        bufferInfo.flags = extractor.sampleFlags
                        muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                    }
                    extractor.advance()
                }
                extractor.unselectTrack(i)
            }

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        } finally {
            try {
                muxer?.stop()
                muxer?.release()
            } catch (ignored: Exception) {}
            extractor.release()
        }
    }

    /**
     * Converts a video segment into a real Animated WebP sticker (512x512, <500KB)
     * compliant with WhatsApp's official animated sticker specification.
     */
    suspend fun createAnimatedStickerFromVideo(
        context: Context,
        videoUri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        targetFrames: Int = 12,
        isCircular: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val duration = (endMs - startMs).coerceIn(800L, 3000L) // WhatsApp allows max 3 sec
        val rawFrames = extractFrames(context, videoUri, startMs, startMs + duration, maxFrames = targetFrames)
        if (rawFrames.isEmpty()) return@withContext false

        val frames = if (isCircular) {
            rawFrames.map { ImageUtils.cropToCircle(it) }
        } else {
            rawFrames
        }

        val frameDuration = (duration / frames.size).toInt().coerceIn(60, 200)

        // Try encoding with quality 60
        var success = AnimatedWebpEncoder.encode(frames, outputFile, frameDurationMs = frameDuration, quality = 60)

        // Ensure strictly under 480 KB (WhatsApp hard limit is 500 KB)
        if (outputFile.exists() && outputFile.length() > 460 * 1024) {
            val halfFrames = frames.filterIndexed { index, _ -> index % 2 == 0 }
            val newDuration = frameDuration * 2
            success = AnimatedWebpEncoder.encode(halfFrames, outputFile, frameDurationMs = newDuration, quality = 40)
        }

        success && outputFile.exists() && outputFile.length() < 500 * 1024
    }

    /**
     * Creates an animated WebP from a static image (2 identical frames)
     * so that mixed packs can be 100% compliant with WhatsApp's animated pack requirements.
     */
    fun createAnimatedWebpFromStatic(sourceBitmap: Bitmap, outputFile: File): Boolean {
        val resized = ImageUtils.resizeAndPad(sourceBitmap, ImageUtils.STICKER_SIZE)
        return AnimatedWebpEncoder.encode(listOf(resized, resized), outputFile, frameDurationMs = 500, quality = 80)
    }

    /**
     * Extracts video frames as bitmaps for creating animated sticker previews or WebP
     */
    suspend fun extractFrames(
        context: Context,
        videoUri: Uri,
        startMs: Long,
        endMs: Long,
        maxFrames: Int = 15
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val frames = mutableListOf<Bitmap>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, videoUri)
            val duration = (endMs - startMs).coerceAtLeast(500L)
            val step = duration / maxFrames

            for (i in 0 until maxFrames) {
                val timeUs = (startMs + (i * step)) * 1000L
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    val resized = ImageUtils.resizeAndPad(frame, ImageUtils.STICKER_SIZE)
                    frames.add(resized)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            retriever.release()
        }
        frames
    }

    /**
     * Creates a representative cover frame from a video
     */
    suspend fun extractThumbnail(
        context: Context,
        videoUri: Uri,
        timeMs: Long = 0L
    ): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, videoUri)
            val frame = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            frame?.let { ImageUtils.resizeAndPad(it, ImageUtils.STICKER_SIZE) }
        } catch (e: Exception) {
            null
        } finally {
            retriever.release()
        }
    }
}
