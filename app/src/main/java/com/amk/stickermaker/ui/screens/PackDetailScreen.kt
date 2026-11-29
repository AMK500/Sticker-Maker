package com.amk.stickermaker.ui.screens

import android.app.Activity
import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.amk.stickermaker.model.Sticker
import com.amk.stickermaker.model.StickerPack
import com.amk.stickermaker.ui.theme.WhatsAppDarkGreen
import com.amk.stickermaker.ui.theme.WhatsAppGreen
import com.amk.stickermaker.whatsapp.WhatsAppUtil
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackDetailScreen(
    pack: StickerPack,
    onBackClick: () -> Unit,
    onAddStickerClick: () -> Unit,
    onAddVideoStickerClick: () -> Unit,
    onDeletePackClick: () -> Unit,
    onDeleteStickerClick: (Sticker) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var previewSticker by remember { mutableStateOf<Sticker?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(pack.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            "${pack.stickers.size} ملصقات (الحد الأدنى 3 لواتساب)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "حذف الحزمة", tint = MaterialTheme.colorScheme.error)
                    }
                }
            )
        },
        bottomBar = {
            // Elevated bottom container with navigation bar insets to prevent overlap
            Surface(
                tonalElevation = 10.dp,
                shadowElevation = 12.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding() // Align above Android system navigation buttons (||| O <)
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp), // Lifted up to match user's green boxes
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                activity?.let {
                                    WhatsAppUtil.addStickerPackToWhatsApp(it, pack, useBusiness = false)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                            enabled = pack.stickers.size >= 3
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إضافة لواتساب", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                activity?.let {
                                    WhatsAppUtil.addStickerPackToWhatsApp(it, pack, useBusiness = true)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            shape = RoundedCornerShape(14.dp),
                            enabled = pack.stickers.size >= 3
                        ) {
                            Text("واتساب للأعمال", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }

                    if (pack.stickers.size < 3) {
                        Text(
                            "متبقي ${3 - pack.stickers.size} ملصقات لتتمكن من إضافتها إلى واتساب",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }
            }
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Add Photo Sticker Tile
            item {
                Card(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clickable { onAddStickerClick() },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(WhatsAppGreen.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = WhatsAppGreen)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "صورة / GIF",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            // Add Video Sticker Tile
            item {
                Card(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clickable { onAddVideoStickerClick() },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(WhatsAppDarkGreen.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = null, tint = WhatsAppGreen)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "فيديو بالصوت",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            // Existing stickers
            items(pack.stickers, key = { it.imageFileName }) { sticker ->
                val stickerFile = File(
                    File(context.filesDir, "stickers_asset/${pack.identifier}"),
                    sticker.imageFileName
                )

                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { previewSticker = sticker }
                        .padding(8.dp)
                ) {
                    if (stickerFile.exists()) {
                        AsyncImage(
                            model = stickerFile,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(sticker.emojis.firstOrNull() ?: "⭐", fontSize = 32.sp)
                        }
                    }

                    // Delete sticker button
                    IconButton(
                        onClick = { onDeleteStickerClick(sticker) },
                        modifier = Modifier
                            .size(26.dp)
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "حذف",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    if (sticker.isVideoStickerWithAudio || sticker.isAnimated) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .clip(RoundedCornerShape(6.dp))
                                .background(WhatsAppGreen)
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                if (sticker.isVideoStickerWithAudio) Icons.AutoMirrored.Filled.VolumeUp else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Sticker Test & Preview Dialog
    previewSticker?.let { sticker ->
        val stickerFile = File(
            File(context.filesDir, "stickers_asset/${pack.identifier}"),
            sticker.imageFileName
        )

        var isPlayingAudio by remember { mutableStateOf(false) }
        var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

        DisposableEffect(sticker) {
            onDispose {
                mediaPlayer?.release()
                mediaPlayer = null
            }
        }

        Dialog(onDismissRequest = {
            mediaPlayer?.release()
            previewSticker = null
        }) {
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
                        "معاينة واختبار الملصق",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // 512x512 preview box
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = stickerFile,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = if (sticker.isAnimated) "ملصق متحرك لواتساب (Animated WebP)" else "ملصق صورة ثابت (WebP)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = WhatsAppGreen
                    )

                    val fileSizeKb = if (stickerFile.exists()) stickerFile.length() / 1024 else 0
                    Text(
                        text = "الحجم: $fileSizeKb كيلوبايت (الحد الأقصى 500KB)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Audio play button if available
                    sticker.audioFileName?.let { audioName ->
                        val audioFile = File(File(context.filesDir, "stickers_asset/${pack.identifier}"), audioName)
                        if (audioFile.exists()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    if (isPlayingAudio) {
                                        mediaPlayer?.pause()
                                        isPlayingAudio = false
                                    } else {
                                        try {
                                            if (mediaPlayer == null) {
                                                mediaPlayer = MediaPlayer().apply {
                                                    setDataSource(audioFile.absolutePath)
                                                    prepare()
                                                    setOnCompletionListener { isPlayingAudio = false }
                                                }
                                            }
                                            mediaPlayer?.start()
                                            isPlayingAudio = true
                                        } catch (e: Exception) {
                                            e.printStackTrace()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppDarkGreen)
                            ) {
                                Icon(
                                    if (isPlayingAudio) Icons.Default.Pause else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPlayingAudio) "إيقاف الصوت" else "تشغيل صوت الملصق")
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            FilledTonalButton(
                                onClick = {
                                    WhatsAppUtil.shareVideoStickerWithAudio(context, audioFile)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إرسال كفيديو بالصوت في محادثة واتساب")
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "💡 لوحة ملصقات واتساب الرسمية تكون متحركة بدون صوت وفق نظام واتساب. لإرسال المقطع مع صوته كاملاً استخدم الزر أعلاه.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                mediaPlayer?.release()
                                previewSticker = null
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("إغلاق")
                        }

                        Button(
                            onClick = {
                                onDeleteStickerClick(sticker)
                                mediaPlayer?.release()
                                previewSticker = null
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("حذف")
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("حذف الحزمة؟") },
            text = { Text("هل أنت متأكد من رغبتك في حذف حزمة '${pack.name}' نهائياً؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeletePackClick()
                    }
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("إلغاء")
                }
            }
        )
    }
}
