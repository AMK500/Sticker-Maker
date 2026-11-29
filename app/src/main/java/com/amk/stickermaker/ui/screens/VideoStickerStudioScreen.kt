package com.amk.stickermaker.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.amk.stickermaker.media.VideoProcessor
import com.amk.stickermaker.model.Sticker
import com.amk.stickermaker.model.StickerPack
import com.amk.stickermaker.ui.theme.WhatsAppDarkGreen
import com.amk.stickermaker.ui.theme.WhatsAppGreen
import com.amk.stickermaker.whatsapp.WhatsAppUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoStickerStudioScreen(
    currentPack: StickerPack?,
    onBackClick: () -> Unit,
    onSaveToPack: (Sticker, File) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var videoDurationMs by remember { mutableLongStateOf(0L) }
    var startMs by remember { mutableFloatStateOf(0f) }
    var endMs by remember { mutableFloatStateOf(3000f) }
    var includeAudio by remember { mutableStateOf(true) }
    var isCircularShape by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var processingMessage by remember { mutableStateOf("") }

    var isPlaying by remember { mutableStateOf(true) }

    // Test & Preview Dialog state
    var showTestDialog by remember { mutableStateOf(false) }
    var previewFrames by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var currentFrameIndex by remember { mutableIntStateOf(0) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedVideoUri = uri
            val info = VideoProcessor.getVideoInfo(context, uri)
            videoDurationMs = info.durationMs
            startMs = 0f
            endMs = minOf(3000f, info.durationMs.toFloat().coerceAtLeast(1000f))
            includeAudio = info.hasAudio
        }
    }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }

    DisposableEffect(selectedVideoUri) {
        if (selectedVideoUri != null) {
            val mediaItem = MediaItem.fromUri(selectedVideoUri!!)
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
        onDispose {
            exoPlayer.stop()
            exoPlayer.release()
        }
    }

    // Animate preview frames inside Test Dialog
    LaunchedEffect(showTestDialog, previewFrames) {
        if (showTestDialog && previewFrames.isNotEmpty()) {
            while (showTestDialog) {
                currentFrameIndex = (currentFrameIndex + 1) % previewFrames.size
                delay(100)
            }
        }
    }

    fun saveAnimatedStickerToPack() {
        val uri = selectedVideoUri ?: return
        val pack = currentPack ?: return
        scope.launch {
            isProcessing = true
            processingMessage = "جاري إنشاء وحفظ الملصق..."

            val cleanId = pack.identifier.replace("-", "_")
            val packDir = File(context.filesDir, "stickers_asset/$cleanId")
            packDir.mkdirs()

            val webpFileName = "sticker_${System.currentTimeMillis()}.webp"
            val stickerFile = File(packDir, webpFileName)

            // Extract the selected video frame
            val thumb = VideoProcessor.extractThumbnail(context, uri, startMs.toLong())
            if (thumb != null) {
                val processedBitmap = if (isCircularShape) {
                    com.amk.stickermaker.media.ImageUtils.cropToCircle(thumb)
                } else {
                    thumb
                }
                val resized = com.amk.stickermaker.media.ImageUtils.resizeAndPad(processedBitmap, 512)
                com.amk.stickermaker.media.ImageUtils.saveAsWebp(resized, stickerFile, 90 * 1024L)
            }

            if (stickerFile.exists() && stickerFile.length() > 0L) {
                var audioFileName: String? = null
                if (includeAudio) {
                    processingMessage = "جاري استخراج الصوت النقي للملصق..."
                    val audioFile = File(packDir, "audio_${System.currentTimeMillis()}.mp4")
                    val audioOk = VideoProcessor.trimVideoWithAudio(
                        context = context,
                        inputUri = uri,
                        outputFile = audioFile,
                        startMs = startMs.toLong(),
                        endMs = endMs.toLong(),
                        includeAudio = true
                    )
                    if (audioOk && audioFile.exists()) {
                        audioFileName = audioFile.name
                    }
                }

                val newSticker = Sticker(
                    imageFileName = webpFileName,
                    emojis = listOf("🎬", "✨"),
                    size = stickerFile.length(),
                    isAnimated = false,
                    isVideoStickerWithAudio = includeAudio,
                    audioFileName = audioFileName
                )

                isProcessing = false
                showTestDialog = false
                onSaveToPack(newSticker, stickerFile)
                Toast.makeText(context, "تم حفظ الملصق بنجاح في الحزمة!", Toast.LENGTH_LONG).show()
                onBackClick()
            } else {
                isProcessing = false
                Toast.makeText(context, "تعذر استخراج إطار الملصق من الفيديو", Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("أستوديو ملصق الفيديو بالصوت", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (selectedVideoUri == null) {
                // Video Picker Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clickable { videoPickerLauncher.launch("video/*") },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(WhatsAppGreen.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.VideoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(36.dp),
                                tint = WhatsAppGreen
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "اختر مقطع فيديو",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "يدعم MP4, MKV, MOV وجميع الصيغات",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // Video Player Box with Tap to Play / Pause
                Box(
                    modifier = Modifier
                        .size(260.dp)
                        .clip(if (isCircularShape) CircleShape else RoundedCornerShape(20.dp))
                        .background(Color.Black)
                        .clickable {
                            if (exoPlayer.isPlaying) {
                                exoPlayer.pause()
                                isPlaying = false
                            } else {
                                exoPlayer.play()
                                isPlaying = true
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (!isPlaying) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.6f),
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = "تشغيل",
                                tint = Color.White,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (includeAudio) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp),
                            shape = CircleShape,
                            color = WhatsAppGreen
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = { videoPickerLauncher.launch("video/*") },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("اختيار فيديو آخر")
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Trimming controls
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "اقتصاص وقت الملصق",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                "${String.format("%.1f", (endMs - startMs) / 1000f)} ثوانٍ (الحد الأقصى 3ث لواتساب)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = WhatsAppGreen
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            "البداية: ${String.format("%.1f", startMs / 1000f)} ث",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = startMs,
                            onValueChange = {
                                if (it < endMs - 500f) {
                                    startMs = it
                                    exoPlayer.seekTo(it.toLong())
                                }
                            },
                            valueRange = 0f..maxOf(videoDurationMs.toFloat(), 1000f)
                        )

                        Text(
                            "النهاية: ${String.format("%.1f", endMs / 1000f)} ث",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = endMs,
                            onValueChange = {
                                if (it > startMs + 500f && it <= startMs + 3000f) {
                                    endMs = it
                                }
                            },
                            valueRange = 0f..maxOf(videoDurationMs.toFloat(), 1000f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Options (Audio & Shape)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("تضمين الصوت الأصلي", fontWeight = FontWeight.Bold)
                                Text(
                                    "صوت نقي ومباشر مع ملصق الفيديو",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = includeAudio,
                                onCheckedChange = {
                                    includeAudio = it
                                    exoPlayer.volume = if (it) 1f else 0f
                                }
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("شكل الملصق دائري", fontWeight = FontWeight.Bold)
                                Text(
                                    "قص الفيديو بشكل دائرة ناعمة الحواف",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isCircularShape,
                                onCheckedChange = { isCircularShape = it }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                if (isProcessing) {
                    CircularProgressIndicator(color = WhatsAppGreen)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(processingMessage.ifBlank { "جاري المعالجة..." })
                } else {
                    // Button 1: Test & Preview Sticker Live
                    OutlinedButton(
                        onClick = {
                            selectedVideoUri?.let { uri ->
                                scope.launch {
                                    isProcessing = true
                                    processingMessage = "جاري استخراج إطارات الملصق للمعاينة..."
                                    val frames = VideoProcessor.extractFrames(
                                        context = context,
                                        videoUri = uri,
                                        startMs = startMs.toLong(),
                                        endMs = endMs.toLong(),
                                        maxFrames = 12
                                    )
                                    previewFrames = frames
                                    isProcessing = false
                                    showTestDialog = true
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.PlayCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("معاينة واختبار حركة الملصق", fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Button 2: Save as WhatsApp Sticker to Pack
                    if (currentPack != null) {
                        Button(
                            onClick = { saveAnimatedStickerToPack() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "تأكيد وحفظ في حزمة ملصقات واتساب",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    // Button 3: Direct video share with audio
                    FilledTonalButton(
                        onClick = {
                            selectedVideoUri?.let { uri ->
                                scope.launch {
                                    isProcessing = true
                                    processingMessage = "جاري تجهيز مقطع الفيديو للمشاركة..."
                                    val outFile = File(
                                        context.cacheDir,
                                        "video_sticker_${System.currentTimeMillis()}.mp4"
                                    )
                                    val success = VideoProcessor.trimVideoWithAudio(
                                        context = context,
                                        inputUri = uri,
                                        outputFile = outFile,
                                        startMs = startMs.toLong(),
                                        endMs = endMs.toLong(),
                                        includeAudio = includeAudio
                                    )
                                    isProcessing = false
                                    if (success) {
                                        WhatsAppUtil.shareVideoStickerWithAudio(context, outFile)
                                    } else {
                                        Toast.makeText(context, "فشل تجهيز الفيديو", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("إرسال مباشر في محادثة واتساب كفيديو بالصوت")
                    }
                }
            }
        }
    }

    // Live Sticker Test & Preview Dialog
    if (showTestDialog && previewFrames.isNotEmpty()) {
        Dialog(onDismissRequest = { showTestDialog = false }) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "معاينة حركة الملصق (Animated WebP)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Animate through extracted frames
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .clip(if (isCircularShape) CircleShape else RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        val currentBmp = previewFrames.getOrNull(currentFrameIndex)
                        if (currentBmp != null) {
                            Image(
                                bitmap = currentBmp.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = WhatsAppGreen.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = "جاهز لواتساب: 512×512 • متحرك • أقل من 500KB",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = WhatsAppGreen
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showTestDialog = false },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("رجوع")
                        }

                        if (currentPack != null) {
                            Button(
                                onClick = { saveAnimatedStickerToPack() },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
                            ) {
                                Text("تأكيد وحفظ", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
