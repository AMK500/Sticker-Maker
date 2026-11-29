package com.amk.stickermaker.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.amk.stickermaker.media.ImageUtils
import com.amk.stickermaker.media.VideoProcessor
import com.amk.stickermaker.model.Sticker
import com.amk.stickermaker.model.StickerPack
import com.amk.stickermaker.ui.theme.WhatsAppDarkGreen
import com.amk.stickermaker.ui.theme.WhatsAppGreen
import com.amk.stickermaker.whatsapp.WhatsAppUtil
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
    var endMs by remember { mutableFloatStateOf(5000f) }
    var includeAudio by remember { mutableStateOf(true) }
    var isCircularShape by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedVideoUri = uri
            val info = VideoProcessor.getVideoInfo(context, uri)
            videoDurationMs = info.durationMs
            startMs = 0f
            endMs = minOf(5000f, info.durationMs.toFloat().coerceAtLeast(1000f))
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("أستوديو ملصق الفيديو بالصوت", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "رجوع")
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
                // Empty state to pick video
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
                // Video Preview Player
                Box(
                    modifier = Modifier
                        .size(260.dp)
                        .clip(if (isCircularShape) CircleShape else RoundedCornerShape(20.dp))
                        .background(Color.Black),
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

                    // Audio Indicator badge
                    if (includeAudio) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp),
                            shape = CircleShape,
                            color = WhatsAppGreen
                        ) {
                            Icon(
                                Icons.Default.VolumeUp,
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

                Spacer(modifier = Modifier.height(20.dp))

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
                                "${String.format("%.1f", (endMs - startMs) / 1000f)} ثوانٍ",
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
                                if (it > startMs + 500f) {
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

                        Divider(modifier = Modifier.padding(vertical = 8.dp))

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

                Spacer(modifier = Modifier.height(24.dp))

                if (isProcessing) {
                    CircularProgressIndicator(color = WhatsAppGreen)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("جاري معالجة ملصق الفيديو بالصوت...")
                } else {
                    // Action 1: Direct Share to WhatsApp
                    Button(
                        onClick = {
                            selectedVideoUri?.let { uri ->
                                scope.launch {
                                    isProcessing = true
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
                            .height(54.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "مشاركة كملصق فيديو بالصوت إلى واتساب",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Action 2: Save as animated sticker in pack if pack is selected
                    if (currentPack != null) {
                        FilledTonalButton(
                            onClick = {
                                selectedVideoUri?.let { uri ->
                                    scope.launch {
                                        isProcessing = true
                                        val thumb = VideoProcessor.extractThumbnail(context, uri, startMs.toLong())
                                        if (thumb != null) {
                                            val fileName = "sticker_${System.currentTimeMillis()}.webp"
                                            val packDir = File(context.filesDir, "stickers_asset/${currentPack.identifier}")
                                            packDir.mkdirs()
                                            val stickerFile = File(packDir, fileName)
                                            ImageUtils.saveAsWebp(thumb, stickerFile, 85)

                                            val newSticker = Sticker(
                                                imageFileName = fileName,
                                                emojis = listOf("🎬", "✨"),
                                                size = stickerFile.length(),
                                                isAnimated = true,
                                                isVideoStickerWithAudio = includeAudio
                                            )
                                            isProcessing = false
                                            onSaveToPack(newSticker, stickerFile)
                                            Toast.makeText(context, "تمت إضافة الملصق للحزمة!", Toast.LENGTH_SHORT).show()
                                            onBackClick()
                                        } else {
                                            isProcessing = false
                                            Toast.makeText(context, "فشل إنشاء الملصق", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("إضافة إلى حزمة '${currentPack.name}'", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
