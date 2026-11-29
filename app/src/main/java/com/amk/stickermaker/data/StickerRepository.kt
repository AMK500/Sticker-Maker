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
        _packs.value = loaded
        return loaded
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
        val current = _packs.value.toMutableList()
        val index = current.indexOfFirst { it.identifier == pack.identifier }
        if (index >= 0) {
            current[index] = pack
        } else {
            current.add(pack)
        }
        savePacks(current)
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
