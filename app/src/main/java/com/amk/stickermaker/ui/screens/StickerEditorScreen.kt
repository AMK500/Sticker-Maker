package com.amk.stickermaker.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amk.stickermaker.media.ImageUtils
import com.amk.stickermaker.model.Sticker
import com.amk.stickermaker.model.StickerPack
import com.amk.stickermaker.ui.theme.WhatsAppGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerEditorScreen(
    currentPack: StickerPack,
    onBackClick: () -> Unit,
    onStickerSaved: (Sticker, File) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var textOverlay by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(android.graphics.Color.WHITE) }
    var isSaving by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        imageUri = uri
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("محرر الملصقات", fontWeight = FontWeight.Bold) },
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
            if (imageUri == null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clickable { imagePickerLauncher.launch("image/*") },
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
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(WhatsAppGreen.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = WhatsAppGreen)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("اختر صورة أو ملصق GIF", fontWeight = FontWeight.Bold)
                        Text(
                            "PNG, JPG, WEBP, GIF",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // Sticker Preview Box
                Box(
                    modifier = Modifier
                        .size(240.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    var previewBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

                    LaunchedEffect(imageUri, textOverlay, selectedColor) {
                        withContext(Dispatchers.IO) {
                            imageUri?.let { uri ->
                                context.contentResolver.openInputStream(uri)?.use { stream ->
                                    val original = BitmapFactory.decodeStream(stream)
                                    if (original != null) {
                                        val resized = ImageUtils.resizeAndPad(original, 512)
                                        val withText = ImageUtils.addTextOverlay(
                                            resized,
                                            textOverlay,
                                            textColor = selectedColor
                                        )
                                        previewBitmap = withText
                                    }
                                }
                            }
                        }
                    }

                    previewBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { imagePickerLauncher.launch("image/*") }) {
                    Text("تغيير الصورة")
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Text Overlay input
                OutlinedTextField(
                    value = textOverlay,
                    onValueChange = { textOverlay = it },
                    label = { Text("كتابة نص على الملصق") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Color choices
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val colors = listOf(
                        android.graphics.Color.WHITE to Color.White,
                        android.graphics.Color.YELLOW to Color.Yellow,
                        android.graphics.Color.RED to Color.Red,
                        android.graphics.Color.GREEN to Color.Green,
                        android.graphics.Color.CYAN to Color.Cyan,
                        android.graphics.Color.BLACK to Color.Black
                    )

                    for ((androidColor, composeColor) in colors) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(composeColor)
                                .border(
                                    width = if (selectedColor == androidColor) 3.dp else 1.dp,
                                    color = if (selectedColor == androidColor) WhatsAppGreen else Color.Gray,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = androidColor }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (isSaving) {
                    CircularProgressIndicator(color = WhatsAppGreen)
                } else {
                    Button(
                        onClick = {
                            imageUri?.let { uri ->
                                scope.launch {
                                    isSaving = true
                                    withContext(Dispatchers.IO) {
                                        context.contentResolver.openInputStream(uri)?.use { stream ->
                                            val original = BitmapFactory.decodeStream(stream)
                                            if (original != null) {
                                                val resized = ImageUtils.resizeAndPad(original, 512)
                                                val finalBitmap = ImageUtils.addTextOverlay(
                                                    resized,
                                                    textOverlay,
                                                    textColor = selectedColor
                                                )
                                                val fileName = "sticker_${System.currentTimeMillis()}.webp"
                                                val packDir = File(context.filesDir, "stickers_asset/${currentPack.identifier}")
                                                packDir.mkdirs()
                                                val file = File(packDir, fileName)
                                                ImageUtils.saveAsWebp(finalBitmap, file, 95 * 1024L)

                                                val sticker = Sticker(
                                                    imageFileName = fileName,
                                                    emojis = listOf("😀"),
                                                    size = file.length()
                                                )
                                                withContext(Dispatchers.Main) {
                                                    onStickerSaved(sticker, file)
                                                    Toast.makeText(context, "تم حفظ الملصق في الحزمة!", Toast.LENGTH_SHORT).show()
                                                    onBackClick()
                                                }
                                            }
                                        }
                                    }
                                    isSaving = false
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("حفظ الملصق في الحزمة", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
