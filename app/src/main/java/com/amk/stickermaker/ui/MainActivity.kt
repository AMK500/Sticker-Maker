package com.amk.stickermaker.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.amk.stickermaker.StickerApplication
import com.amk.stickermaker.model.StickerPack
import com.amk.stickermaker.ui.components.UpdateDialog
import com.amk.stickermaker.ui.screens.*
import com.amk.stickermaker.ui.theme.StickerMakerTheme
import com.amk.stickermaker.ui.theme.WhatsAppGreen
import com.amk.stickermaker.updater.UpdateCheckResult
import com.amk.stickermaker.updater.UpdateInfo
import kotlinx.coroutines.launch
import java.util.UUID

sealed class Screen {
    object Home : Screen()
    data class PackDetail(val packId: String) : Screen()
    data class VideoStudio(val packId: String? = null) : Screen()
    data class StickerEditor(val packId: String) : Screen()
    object Settings : Screen()
}

class MainActivity : ComponentActivity() {

    private val repository by lazy { (application as StickerApplication).repository }
    private val updaterManager by lazy { (application as StickerApplication).updaterManager }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 200) {
            if (resultCode == RESULT_OK) {
                Toast.makeText(this, "تمت إضافة حزمة الملصقات إلى واتساب بنجاح! 🎉", Toast.LENGTH_LONG).show()
            } else if (resultCode == RESULT_CANCELED) {
                val validationError = data?.getStringExtra("validation_error")
                if (!validationError.isNullOrBlank()) {
                    Toast.makeText(this, "تنبيه واتساب: $validationError", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            StickerMakerTheme {
                val packs by repository.packs.collectAsState()
                var currentScreen by remember { mutableStateOf<Screen>(Screen.Home) }
                var showCreatePackDialog by remember { mutableStateOf(false) }
                var autoUpdateInfo by remember { mutableStateOf<UpdateInfo?>(null) }

                // Check for updates on startup
                LaunchedEffect(Unit) {
                    launch {
                        when (val res = updaterManager.checkForUpdate()) {
                            is UpdateCheckResult.UpdateAvailable -> {
                                autoUpdateInfo = res.info
                            }
                            else -> {}
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when (val screen = currentScreen) {
                        is Screen.Home -> {
                            HomeScreen(
                                packs = packs,
                                onCreatePackClick = { showCreatePackDialog = true },
                                onPackClick = { pack ->
                                    currentScreen = Screen.PackDetail(pack.identifier)
                                },
                                onVideoStickerClick = {
                                    currentScreen = Screen.VideoStudio(null)
                                },
                                onSettingsClick = {
                                    currentScreen = Screen.Settings
                                }
                            )
                        }

                        is Screen.PackDetail -> {
                            val pack = packs.find { it.identifier == screen.packId }
                            if (pack != null) {
                                PackDetailScreen(
                                    pack = pack,
                                    onBackClick = { currentScreen = Screen.Home },
                                    onAddStickerClick = {
                                        currentScreen = Screen.StickerEditor(pack.identifier)
                                    },
                                    onAddVideoStickerClick = {
                                        currentScreen = Screen.VideoStudio(pack.identifier)
                                    },
                                    onDeletePackClick = {
                                        repository.deletePack(pack.identifier)
                                        currentScreen = Screen.Home
                                    },
                                    onDeleteStickerClick = { sticker ->
                                        val updatedStickers = pack.stickers.filter { it.imageFileName != sticker.imageFileName }.toMutableList()
                                        repository.addOrUpdatePack(pack.copy(stickers = updatedStickers))
                                    }
                                )
                            } else {
                                currentScreen = Screen.Home
                            }
                        }

                        is Screen.VideoStudio -> {
                            val targetPack = screen.packId?.let { id -> packs.find { it.identifier == id } }
                            VideoStickerStudioScreen(
                                currentPack = targetPack,
                                onBackClick = {
                                    currentScreen = if (targetPack != null) Screen.PackDetail(targetPack.identifier) else Screen.Home
                                },
                                onSaveToPack = { newSticker, _ ->
                                    targetPack?.let { p ->
                                        val updated = p.stickers.toMutableList().apply { add(newSticker) }
                                        repository.addOrUpdatePack(p.copy(stickers = updated, animatedStickerPack = false))
                                    }
                                }
                            )
                        }

                        is Screen.StickerEditor -> {
                            val pack = packs.find { it.identifier == screen.packId }
                            if (pack != null) {
                                StickerEditorScreen(
                                    currentPack = pack,
                                    onBackClick = { currentScreen = Screen.PackDetail(pack.identifier) },
                                    onStickerSaved = { sticker, _ ->
                                        val updated = pack.stickers.toMutableList().apply { add(sticker) }
                                        repository.addOrUpdatePack(pack.copy(stickers = updated))
                                    }
                                )
                            } else {
                                currentScreen = Screen.Home
                            }
                        }

                        is Screen.Settings -> {
                            SettingsScreen(
                                updaterManager = updaterManager,
                                onBackClick = { currentScreen = Screen.Home }
                            )
                        }
                    }

                    // Create Pack Dialog
                    if (showCreatePackDialog) {
                        var packName by remember { mutableStateOf("") }
                        var publisherName by remember { mutableStateOf("") }

                        AlertDialog(
                            onDismissRequest = { showCreatePackDialog = false },
                            title = { Text("إنشاء حزمة ملصقات جديدة", fontWeight = FontWeight.Bold) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = packName,
                                        onValueChange = { packName = it },
                                        label = { Text("اسم الحزمة (مثال: ملصقات مميزة)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = publisherName,
                                        onValueChange = { publisherName = it },
                                        label = { Text("اسم الناشر / المصمم") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        if (packName.isNotBlank() && publisherName.isNotBlank()) {
                                            val newPack = StickerPack(
                                                identifier = "pack_${System.currentTimeMillis()}",
                                                name = packName.trim(),
                                                publisher = publisherName.trim(),
                                                trayImageFile = "tray_icon.png"
                                            )
                                            repository.addOrUpdatePack(newPack)
                                            showCreatePackDialog = false
                                            currentScreen = Screen.PackDetail(newPack.identifier)
                                        } else {
                                            Toast.makeText(this@MainActivity, "يرجى كتابة اسم الحزمة واسم الناشر", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("إنشاء")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showCreatePackDialog = false }) {
                                    Text("إلغاء")
                                }
                            }
                        )
                    }

                    // Auto Update Dialog
                    autoUpdateInfo?.let { info ->
                        UpdateDialog(
                            updateInfo = info,
                            onConfirmUpdate = {
                                updaterManager.startDownloadAndInstall(info)
                                autoUpdateInfo = null
                            },
                            onDismiss = {
                                autoUpdateInfo = null
                            }
                        )
                    }
                }
            }
        }
    }
}
