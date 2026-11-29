package com.amk.stickermaker.data

import android.content.Context
import com.amk.stickermaker.model.Sticker
import com.amk.stickermaker.model.StickerPack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class StickerRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val packsFile = File(context.filesDir, "sticker_packs.json")
    private val assetsBaseDir = File(context.filesDir, "stickers_asset").apply {
        if (!exists()) mkdirs()
    }

    private val _packs = MutableStateFlow<List<StickerPack>>(emptyList())
    val packs: StateFlow<List<StickerPack>> = _packs.asStateFlow()

    init {
        loadPacks()
    }

    @Synchronized
    fun loadPacks(): List<StickerPack> {
        val loaded = if (packsFile.exists()) {
            try {
                val content = packsFile.readText()
                json.decodeFromString<List<StickerPack>>(content)
            } catch (e: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
        val sanitized = loaded.map { pack ->
            if (pack.identifier.contains("-")) {
                val cleanId = pack.identifier.replace("-", "_")
                val oldDir = File(assetsBaseDir, pack.identifier)
                val newDir = File(assetsBaseDir, cleanId)
                if (oldDir.exists() && !newDir.exists()) {
                    oldDir.renameTo(newDir)
                }
                pack.copy(identifier = cleanId)
            } else {
                pack
            }
        }
        _packs.value = sanitized
        return sanitized
    }

    @Synchronized
    fun savePacks(list: List<StickerPack>) {
        _packs.value = list
        try {
            val content = json.encodeToString(list)
            packsFile.writeText(content)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun getPack(identifier: String): StickerPack? {
        return _packs.value.find { it.identifier == identifier }
    }

    fun addOrUpdatePack(pack: StickerPack) {
        ensureTrayIcon(pack)
        val current = _packs.value.toMutableList()
        val index = current.indexOfFirst { it.identifier == pack.identifier }
        if (index >= 0) {
            current[index] = pack
        } else {
            current.add(pack)
        }
        savePacks(current)
    }

    fun ensureTrayIcon(pack: StickerPack) {
        try {
            val packDir = getPackDirectory(pack.identifier)
            val trayName = pack.trayImageFile.ifBlank { "tray_icon.png" }
            val trayFile = File(packDir, trayName)
            if (!trayFile.exists() || trayFile.length() == 0L) {
                val firstSticker = pack.stickers.firstOrNull()
                if (firstSticker != null) {
                    val stickerFile = File(packDir, firstSticker.imageFileName)
                    if (stickerFile.exists()) {
                        val bmp = android.graphics.BitmapFactory.decodeFile(stickerFile.absolutePath)
                        if (bmp != null) {
                            val trayBmp = com.amk.stickermaker.media.ImageUtils.createTrayIcon(bmp)
                            com.amk.stickermaker.media.ImageUtils.saveAsPng(trayBmp, trayFile)
                            return
                        }
                    }
                }
                // Generate default 96x96 PNG
                val defaultBmp = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(defaultBmp)
                val paint = android.graphics.Paint().apply {
                    color = android.graphics.Color.parseColor("#25D366")
                    isAntiAlias = true
                }
                canvas.drawRoundRect(0f, 0f, 96f, 96f, 24f, 24f, paint)
                com.amk.stickermaker.media.ImageUtils.saveAsPng(defaultBmp, trayFile)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun deletePack(identifier: String) {
        val current = _packs.value.filter { it.identifier != identifier }
        savePacks(current)
        // clean up folder
        val packDir = File(assetsBaseDir, identifier)
        if (packDir.exists()) {
            packDir.deleteRecursively()
        }
    }

    fun getPackDirectory(identifier: String): File {
        val dir = File(assetsBaseDir, identifier)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getStickerFile(identifier: String, fileName: String): File {
        return File(getPackDirectory(identifier), fileName)
    }
}
